package com.webhook.platform.webhook.endpoint;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.webhook.platform.webhook.endpoint.dto.CreateEndpointRequest;
import com.webhook.platform.webhook.endpoint.dto.EndpointResponse;
import com.webhook.platform.webhook.endpoint.dto.PageResponse;
import com.webhook.platform.webhook.endpoint.dto.ReplaceSubscriptionsRequest;
import com.webhook.platform.webhook.endpoint.dto.RotateSecretResponse;
import com.webhook.platform.webhook.endpoint.dto.SubscriptionResponse;
import com.webhook.platform.webhook.endpoint.dto.UpdateEndpointRequest;

@RestController
@RequestMapping("/api/v1/endpoints")
public class EndpointController {

    private final EndpointService endpointService;

    public EndpointController(EndpointService endpointService) {
        this.endpointService = endpointService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EndpointResponse create(@Valid @RequestBody CreateEndpointRequest request) {
        return endpointService.create(request);
    }

    @GetMapping
    public PageResponse<EndpointResponse> list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return endpointService.list(page, size);
    }

    @GetMapping("/{id}")
    public EndpointResponse get(@PathVariable UUID id) {
        return endpointService.get(id);
    }

    @PutMapping("/{id}")
    public EndpointResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateEndpointRequest request) {
        return endpointService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        endpointService.delete(id);
    }

    @PostMapping("/{id}/rotate-secret")
    public RotateSecretResponse rotateSecret(@PathVariable UUID id) {
        return endpointService.rotateSecret(id);
    }

    @GetMapping("/{id}/subscriptions")
    public SubscriptionResponse listSubscriptions(@PathVariable UUID id) {
        return endpointService.listSubscriptions(id);
    }

    @PutMapping("/{id}/subscriptions")
    public SubscriptionResponse replaceSubscriptions(
            @PathVariable UUID id, @Valid @RequestBody ReplaceSubscriptionsRequest request) {
        return endpointService.replaceSubscriptions(id, request);
    }
}
