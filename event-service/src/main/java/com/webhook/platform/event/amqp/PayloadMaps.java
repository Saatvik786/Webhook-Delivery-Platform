package com.webhook.platform.event.amqp;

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

    public static Integer optionalInt(Map<String, Object> payload, String key) {
        Object value = payload == null ? null : payload.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        String text = String.valueOf(value);
        if (text.isBlank() || "null".equals(text)) {
            return null;
        }
        return Integer.parseInt(text);
    }

    public static String optionalString(Map<String, Object> payload, String key) {
        Object value = payload == null ? null : payload.get(key);
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        return text.isBlank() || "null".equals(text) ? null : text;
    }
}
