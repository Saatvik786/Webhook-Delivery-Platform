package com.webhook.platform.delivery.http;

import java.util.regex.Pattern;

public final class ErrorSanitizer {

    private static final Pattern QUERY = Pattern.compile("\\?[^\\s]*");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+");
    private static final Pattern TOKEN = Pattern.compile("(?i)(bearer\\s+)?[A-Za-z0-9_\\-]{20,}\\.[A-Za-z0-9_\\-]{10,}");
    private static final Pattern AUTH_HEADER = Pattern.compile("(?i)(authorization|cookie|set-cookie)\\s*[:=]\\s*[^\\s]+");

    private ErrorSanitizer() {
    }

    public static String sanitize(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String cleaned = QUERY.matcher(message).replaceAll("");
        cleaned = AUTH_HEADER.matcher(cleaned).replaceAll("$1=[redacted]");
        cleaned = TOKEN.matcher(cleaned).replaceAll("[redacted]");
        cleaned = EMAIL.matcher(cleaned).replaceAll("[redacted]");
        if (cleaned.length() > 200) {
            cleaned = cleaned.substring(0, 200);
        }
        return cleaned;
    }
}
