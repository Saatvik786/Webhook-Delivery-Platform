package com.webhook.platform.auth.apikey;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.webhook.platform.auth.apikey.dto.ResolveApiKeyRequest;
import com.webhook.platform.auth.apikey.dto.ResolveApiKeyResponse;

@RestController
@RequestMapping("/internal/api-keys")
public class InternalApiKeyController {

    private final ApiKeyService apiKeyService;

    public InternalApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping("/resolve")
    public ResolveApiKeyResponse resolve(@Valid @RequestBody ResolveApiKeyRequest request) {
        return apiKeyService.resolve(request.keyHash());
    }
}
