package com.webhook.platform.gateway.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import com.webhook.platform.gateway.web.GatewayHeaders;

public final class StubBackend implements AutoCloseable {

    /** Header the render profile sets; all values are recorded so duplicates would show. */
    public static final String GATEWAY_ORIGIN = "X-Gateway-Origin";

    private final HttpServer server;
    private final AtomicInteger resolveCalls = new AtomicInteger();
    private final List<RecordedRequest> downstream = new CopyOnWriteArrayList<>();
    private volatile String expectedHash = "";
    private volatile String expectedSecret = "test-internal-secret";
    private volatile String resolveToken = "";
    private volatile int resolveRateLimit = 60;
    private volatile int resolveStatus = 200;

    public StubBackend() {
        try {
            this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        server.createContext("/internal/api-keys/resolve", this::handleResolve);
        server.createContext("/api/v1", this::handleDownstream);
        server.createContext("/actuator/health", this::handleHealth);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
    }

    public String baseUri() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public void reset() {
        resolveCalls.set(0);
        downstream.clear();
        resolveStatus = 200;
        resolveRateLimit = 60;
    }

    public void setExpectedHash(String expectedHash) {
        this.expectedHash = expectedHash;
    }

    public void setResolveToken(String resolveToken) {
        this.resolveToken = resolveToken;
    }

    public void setResolveRateLimit(int resolveRateLimit) {
        this.resolveRateLimit = resolveRateLimit;
    }

    public void setResolveStatus(int resolveStatus) {
        this.resolveStatus = resolveStatus;
    }

    public int resolveCalls() {
        return resolveCalls.get();
    }

    public List<RecordedRequest> downstream() {
        return new ArrayList<>(downstream);
    }

    public RecordedRequest lastDownstream() {
        return downstream.get(downstream.size() - 1);
    }

    private void handleResolve(HttpExchange exchange) throws IOException {
        resolveCalls.incrementAndGet();
        String secret = exchange.getRequestHeaders().getFirst(GatewayHeaders.INTERNAL_GATEWAY_SECRET);
        String body = readBody(exchange);
        if (expectedSecret == null || !expectedSecret.equals(secret) || !body.contains(expectedHash)) {
            write(exchange, 401, "{\"title\":\"Unauthorized\"}");
            return;
        }
        if (resolveStatus != 200) {
            write(exchange, resolveStatus, "{\"title\":\"Error\"}");
            return;
        }
        String json = "{\"accessToken\":\"" + resolveToken + "\",\"expiresIn\":60,\"rateLimitPerMinute\":"
                + resolveRateLimit + "}";
        write(exchange, 200, json);
    }

    private void handleDownstream(HttpExchange exchange) throws IOException {
        downstream.add(new RecordedRequest(
                exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders().getFirst("Authorization"),
                exchange.getRequestHeaders().getFirst(GatewayHeaders.TENANT_ID),
                exchange.getRequestHeaders().getFirst(GatewayHeaders.API_KEY),
                exchange.getRequestHeaders().getFirst(GatewayHeaders.INTERNAL_GATEWAY_SECRET),
                exchange.getRequestHeaders().get(GATEWAY_ORIGIN)));
        readBody(exchange);
        int status = "POST".equalsIgnoreCase(exchange.getRequestMethod())
                        && exchange.getRequestURI().getPath().endsWith("/register")
                ? 201
                : 200;
        write(exchange, status, "{\"ok\":true}");
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        readBody(exchange);
        write(exchange, 200, "{\"status\":\"UP\"}");
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream in = exchange.getRequestBody()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void write(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }

    public record RecordedRequest(
            String method,
            String path,
            String authorization,
            String tenantId,
            String apiKey,
            String internalSecret,
            List<String> gatewayOrigin) {
    }
}
