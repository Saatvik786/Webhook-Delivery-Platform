package com.webhook.platform.delivery.amqp;

import java.util.Map;
import java.util.UUID;

public final class PayloadMaps {

    private PayloadMaps() {
    }

    public static String requireString(Map<String, Object> payload, String key) {
        Object value = payload == null ? null : payload.get(key);
        if (value == null) {
            throw new IllegalArgumentException("payload missing " + key);
        }
        String text = String.valueOf(value);
        if (text.isBlank()) {
            throw new IllegalArgumentException("payload missing " + key);
        }
        return text;
    }

    public static UUID requireUuid(Map<String, Object> payload, String key) {
        Object value = payload == null ? null : payload.get(key);
        if (value instanceof UUID uuid) {
            return uuid;
        }
        return UUID.fromString(requireString(payload, key));
    }

    public static long requireLong(Map<String, Object> payload, String key) {
        Object value = payload == null ? null : payload.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(requireString(payload, key));
    }

    public static int optionalInt(Map<String, Object> payload, String key, int fallback) {
        Object value = payload == null ? null : payload.get(key);
        if (value == null) {
            return fallback;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        String text = String.valueOf(value);
        if (text.isBlank() || "null".equals(text)) {
            return fallback;
        }
        return Integer.parseInt(text);
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> optionalMap(Map<String, Object> payload, String key) {
        Object value = payload == null ? null : payload.get(key);
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return Map.of();
    }
}
