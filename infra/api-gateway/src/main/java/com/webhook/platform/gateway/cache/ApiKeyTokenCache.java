package com.webhook.platform.gateway.cache;

import java.time.Duration;

import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.webhook.platform.gateway.auth.CachedApiKeyJwt;
import com.webhook.platform.gateway.config.PlatformGatewayProperties;

import reactor.core.publisher.Mono;

@Component
public class ApiKeyTokenCache {

    static final String KEY_PREFIX = "gateway:apikey:jwt:";

    private final ReactiveStringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public ApiKeyTokenCache(
            ReactiveStringRedisTemplate redis, ObjectMapper objectMapper, PlatformGatewayProperties properties) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.ttl = properties.getApiKey().getCacheTtl();
    }

    public Mono<CachedApiKeyJwt> get(String keyHash) {
        return redis.opsForValue().get(KEY_PREFIX + keyHash).map(this::read);
    }

    public Mono<CachedApiKeyJwt> put(String keyHash, CachedApiKeyJwt value) {
        return redis.opsForValue().set(KEY_PREFIX + keyHash, write(value), ttl).thenReturn(value);
    }

    private String write(CachedApiKeyJwt value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize API-key JWT cache entry", ex);
        }
    }

    private CachedApiKeyJwt read(String json) {
        try {
            return objectMapper.readValue(json, CachedApiKeyJwt.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to deserialize API-key JWT cache entry", ex);
        }
    }
}
