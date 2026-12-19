package com.webhook.platform.gateway.ratelimit;

import java.time.Duration;
import java.time.Instant;

import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;

import reactor.core.publisher.Mono;

@Component
public class RedisFixedWindowRateLimiter {

    static final String KEY_PREFIX = "gateway:rl:";

    private final ReactiveStringRedisTemplate redis;

    public RedisFixedWindowRateLimiter(ReactiveStringRedisTemplate redis) {
        this.redis = redis;
    }

    public Mono<Boolean> tryAcquire(String dimension, String id, int limitPerMinute) {
        long window = Instant.now().getEpochSecond() / 60;
        String key = KEY_PREFIX + dimension + ":" + id + ":" + window;
        return redis.opsForValue()
                .increment(key)
                .flatMap(count -> {
                    Mono<Boolean> expire = count == 1
                            ? redis.expire(key, Duration.ofMinutes(2))
                            : Mono.just(true);
                    return expire.thenReturn(count <= limitPerMinute);
                });
    }
}
