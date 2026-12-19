package com.webhook.platform.auth.apikey;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.webhook.platform.auth.apikey.dto.ApiKeyResponse;
import com.webhook.platform.auth.apikey.dto.CreateApiKeyRequest;
import com.webhook.platform.auth.apikey.dto.ResolveApiKeyResponse;
import com.webhook.platform.auth.config.AuthProperties;
import com.webhook.platform.auth.exception.AuthExceptions;
import com.webhook.platform.auth.security.JwtSigner;
import com.webhook.platform.common.security.JwtClaimNames;
import com.webhook.platform.common.security.TenantContext;
import com.webhook.platform.common.security.TenantContextHolder;

@Service
public class ApiKeyService {

    private static final String KEY_PREFIX = "whk_live_";
    private static final int DEFAULT_RATE_LIMIT = 60;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyHasher apiKeyHasher;
    private final JwtSigner jwtSigner;
    private final AuthProperties properties;

    public ApiKeyService(
            ApiKeyRepository apiKeyRepository,
            ApiKeyHasher apiKeyHasher,
            JwtSigner jwtSigner,
            AuthProperties properties) {
        this.apiKeyRepository = apiKeyRepository;
        this.apiKeyHasher = apiKeyHasher;
        this.jwtSigner = jwtSigner;
        this.properties = properties;
    }

    @Transactional
    public ApiKeyResponse create(CreateApiKeyRequest request) {
        TenantContext context = requireAdminUser();
        byte[] secret = new byte[32];
        RANDOM.nextBytes(secret);
        String rawKey = KEY_PREFIX + HexFormat.of().formatHex(secret);
        Instant now = Instant.now();
        int rateLimit = request.rateLimitPerMinute() == null ? DEFAULT_RATE_LIMIT : request.rateLimitPerMinute();
        ApiKey key = apiKeyRepository.save(new ApiKey(
                UUID.randomUUID(),
                context.tenantId(),
                request.name(),
                rawKey.substring(0, Math.min(16, rawKey.length())),
                apiKeyHasher.hash(rawKey),
                request.scopes(),
                rateLimit,
                null,
                now));
        return toResponse(key, rawKey);
    }

    @Transactional(readOnly = true)
    public List<ApiKeyResponse> list() {
        TenantContext context = requireAdminUser();
        return apiKeyRepository.findByTenantIdOrderByCreatedAtDesc(context.tenantId()).stream()
                .map(key -> toResponse(key, null))
                .toList();
    }

    @Transactional
    public void revoke(UUID id) {
        TenantContext context = requireAdminUser();
        ApiKey key = apiKeyRepository
                .findByIdAndTenantId(id, context.tenantId())
                .orElseThrow(() -> AuthExceptions.notFound("API key not found"));
        if (key.getRevokedAt() == null) {
            key.revoke(Instant.now());
        }
    }

    @Transactional(readOnly = true)
    public ResolveApiKeyResponse resolve(String keyHash) {
        ApiKey key = apiKeyRepository
                .findByKeyHash(keyHash)
                .orElseThrow(() -> AuthExceptions.unauthorized("Invalid API key"));
        if (!key.isUsable(Instant.now())) {
            throw AuthExceptions.unauthorized("Invalid API key");
        }
        String token = jwtSigner.signApiKeyToken(
                key.getId(),
                key.getTenantId(),
                key.getScopes(),
                properties.getJwt().getApiKeyTokenTtl());
        return new ResolveApiKeyResponse(
                token, properties.getJwt().getApiKeyTokenTtl().toSeconds(), key.getRateLimitPerMinute());
    }

    private TenantContext requireAdminUser() {
        TenantContext context = TenantContextHolder.require();
        if (!JwtClaimNames.TOKEN_TYPE_USER.equals(context.tokenType())
                || !"ADMIN".equals(context.role())) {
            throw AuthExceptions.forbidden("Admin user token required");
        }
        return context;
    }

    private static ApiKeyResponse toResponse(ApiKey key, String rawKey) {
        return new ApiKeyResponse(
                key.getId(),
                key.getName(),
                key.getKeyPrefix(),
                key.getScopes(),
                key.getRateLimitPerMinute(),
                key.getExpiresAt(),
                key.getRevokedAt(),
                key.getCreatedAt(),
                rawKey);
    }
}
