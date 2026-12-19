package com.webhook.platform.webhook.endpoint;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.common.security.TenantContextHolder;
import com.webhook.platform.webhook.crypto.AesGcmEncryptor;
import com.webhook.platform.webhook.endpoint.dto.CreateEndpointRequest;
import com.webhook.platform.webhook.endpoint.dto.EndpointResponse;
import com.webhook.platform.webhook.endpoint.dto.PageResponse;
import com.webhook.platform.webhook.endpoint.dto.ReplaceSubscriptionsRequest;
import com.webhook.platform.webhook.endpoint.dto.RotateSecretResponse;
import com.webhook.platform.webhook.endpoint.dto.SubscriptionResponse;
import com.webhook.platform.webhook.endpoint.dto.UpdateEndpointRequest;
import com.webhook.platform.webhook.exception.WebhookExceptions;
import com.webhook.platform.webhook.outbox.OutboxWriter;

@Service
public class EndpointService {

    private static final int DEFAULT_TIMEOUT_MS = 10_000;
    private static final int DEFAULT_MAX_RETRIES = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EndpointRepository endpointRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final AesGcmEncryptor encryptor;
    private final OutboxWriter outboxWriter;

    public EndpointService(
            EndpointRepository endpointRepository,
            SubscriptionRepository subscriptionRepository,
            AesGcmEncryptor encryptor,
            OutboxWriter outboxWriter) {
        this.endpointRepository = endpointRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.encryptor = encryptor;
        this.outboxWriter = outboxWriter;
    }

    @Transactional
    public EndpointResponse create(CreateEndpointRequest request) {
        UUID tenantId = TenantContextHolder.require().tenantId();
        Instant now = Instant.now();
        String url = EndpointUrlValidator.requireHttpsUrl(request.url());
        String plaintext = newSigningSecret();
        Endpoint endpoint = endpointRepository.save(new Endpoint(
                UUID.randomUUID(),
                tenantId,
                url,
                request.description(),
                encryptor.encrypt(plaintext.getBytes(StandardCharsets.UTF_8)),
                request.timeoutMs() == null ? DEFAULT_TIMEOUT_MS : request.timeoutMs(),
                request.maxRetries() == null ? DEFAULT_MAX_RETRIES : request.maxRetries(),
                now));
        outboxWriter.appendEndpointUpserted(endpoint, now);
        outboxWriter.appendSecretProjected(endpoint, now);
        replaceSubscriptions(endpoint, request.eventTypes(), now);
        return EndpointResponse.from(endpoint, plaintext);
    }

    @Transactional(readOnly = true)
    public PageResponse<EndpointResponse> list(int page, int size) {
        UUID tenantId = TenantContextHolder.require().tenantId();
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        Page<Endpoint> result = endpointRepository.findByTenantIdAndStatusNot(
                tenantId,
                EndpointStatus.DELETED,
                PageRequest.of(safePage, safeSize, Sort.by("createdAt").descending()));
        return new PageResponse<>(
                result.getContent().stream().map(EndpointResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public EndpointResponse get(UUID id) {
        return EndpointResponse.from(requireActive(id));
    }

    @Transactional
    public EndpointResponse update(UUID id, UpdateEndpointRequest request) {
        Endpoint endpoint = requireActive(id);
        Instant now = Instant.now();
        EndpointStatus status = parseMutableStatus(request.status());
        endpoint.updateConfig(
                EndpointUrlValidator.requireHttpsUrl(request.url()),
                request.description(),
                request.timeoutMs() == null ? endpoint.getTimeoutMs() : request.timeoutMs(),
                request.maxRetries() == null ? endpoint.getMaxRetries() : request.maxRetries(),
                status,
                now);
        outboxWriter.appendEndpointUpserted(endpoint, now);
        return EndpointResponse.from(endpoint);
    }

    @Transactional
    public void delete(UUID id) {
        Endpoint endpoint = requireActive(id);
        Instant now = Instant.now();
        endpoint.markDeleted(now);
        outboxWriter.appendEndpointDeleted(endpoint, now);
    }

    @Transactional
    public RotateSecretResponse rotateSecret(UUID id) {
        Endpoint endpoint = requireActive(id);
        Instant now = Instant.now();
        String plaintext = newSigningSecret();
        endpoint.rotateSecret(encryptor.encrypt(plaintext.getBytes(StandardCharsets.UTF_8)), now);
        outboxWriter.appendSecretProjected(endpoint, now);
        return new RotateSecretResponse(endpoint.getId(), plaintext, endpoint.getSecretVersion());
    }

    @Transactional(readOnly = true)
    public SubscriptionResponse listSubscriptions(UUID id) {
        Endpoint endpoint = requireActive(id);
        List<String> types = subscriptionRepository
                .findByEndpointIdAndTenantIdOrderByEventTypeAsc(endpoint.getId(), endpoint.getTenantId())
                .stream()
                .map(Subscription::getEventType)
                .toList();
        return new SubscriptionResponse(endpoint.getId(), types, endpoint.getSubscriptionVersion());
    }

    @Transactional
    public SubscriptionResponse replaceSubscriptions(UUID id, ReplaceSubscriptionsRequest request) {
        Endpoint endpoint = requireActive(id);
        Instant now = Instant.now();
        replaceSubscriptions(endpoint, request.eventTypes(), now);
        return listSubscriptions(endpoint.getId());
    }

    private void replaceSubscriptions(Endpoint endpoint, List<String> requested, Instant now) {
        Set<String> desired = normalizeEventTypes(requested);
        List<Subscription> existing =
                subscriptionRepository.findByEndpointIdAndTenantIdOrderByEventTypeAsc(endpoint.getId(), endpoint.getTenantId());
        Set<String> current = existing.stream().map(Subscription::getEventType).collect(Collectors.toCollection(LinkedHashSet::new));
        if (current.equals(desired)) {
            return;
        }
        endpoint.bumpSubscriptionVersion(now);
        for (String eventType : current) {
            if (!desired.contains(eventType)) {
                subscriptionRepository.deleteByEndpointIdAndTenantIdAndEventType(
                        endpoint.getId(), endpoint.getTenantId(), eventType);
                outboxWriter.appendSubscriptionDeleted(endpoint, eventType, now);
            }
        }
        for (String eventType : desired) {
            if (!current.contains(eventType)) {
                subscriptionRepository.save(new Subscription(
                        UUID.randomUUID(), endpoint.getId(), endpoint.getTenantId(), eventType, now));
                outboxWriter.appendSubscriptionUpserted(endpoint, eventType, now);
            }
        }
    }

    private Endpoint requireActive(UUID id) {
        UUID tenantId = TenantContextHolder.require().tenantId();
        Endpoint endpoint = endpointRepository
                .findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> WebhookExceptions.notFound("Endpoint not found"));
        if (endpoint.getStatus() == EndpointStatus.DELETED) {
            throw WebhookExceptions.notFound("Endpoint not found");
        }
        return endpoint;
    }

    private static EndpointStatus parseMutableStatus(String raw) {
        try {
            EndpointStatus status = EndpointStatus.valueOf(raw.trim().toUpperCase());
            if (status == EndpointStatus.DELETED) {
                throw WebhookExceptions.badRequest("Use DELETE to remove an endpoint");
            }
            return status;
        } catch (IllegalArgumentException ex) {
            throw WebhookExceptions.badRequest("status must be ACTIVE or DISABLED");
        }
    }

    private static Set<String> normalizeEventTypes(List<String> requested) {
        if (requested == null || requested.isEmpty()) {
            return Set.of();
        }
        Set<String> types = new LinkedHashSet<>();
        for (String raw : requested) {
            if (raw == null || raw.isBlank()) {
                throw WebhookExceptions.badRequest("eventTypes must not contain blanks");
            }
            String eventType = raw.trim();
            if (eventType.length() > 200) {
                throw WebhookExceptions.badRequest("eventType is too long");
            }
            types.add(eventType);
        }
        return types;
    }

    private static String newSigningSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return "whsec_" + HexFormat.of().formatHex(bytes);
    }
}
