package com.webhook.platform.delivery.http;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.io.HttpClientConnectionManager;
import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.ssl.SSLContexts;
import org.apache.hc.core5.util.Timeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.webhook.platform.delivery.config.DeliveryProperties;

@Component
public class ApacheCustomerHttpClient implements CustomerHttpClient {

    private static final Logger log = LoggerFactory.getLogger(ApacheCustomerHttpClient.class);

    private final CloseableHttpClient httpClient;
    private final DeliveryProperties properties;

    public ApacheCustomerHttpClient(DeliveryProperties properties) {
        this.properties = properties;
        HttpClientConnectionManager manager = PoolingHttpClientConnectionManagerBuilder.create()
                .setTlsSocketStrategy(new DefaultClientTlsStrategy(SSLContexts.createSystemDefault()))
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(
                                Timeout.of(properties.getHttp().getConnectTimeoutMs(), TimeUnit.MILLISECONDS))
                        .build())
                .build();
        this.httpClient = HttpClients.custom()
                .setConnectionManager(manager)
                .disableRedirectHandling()
                .build();
    }

    @Override
    public HttpPostResult post(URI uri, String jsonBody, Map<String, String> headers, int timeoutMs) {
        long started = System.nanoTime();
        HttpPost request = new HttpPost(uri);
        request.setEntity(new StringEntity(jsonBody, StandardCharsets.UTF_8));
        request.setHeader("Content-Type", "application/json");
        headers.forEach(request::setHeader);
        request.setConfig(RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.of(properties.getHttp().getConnectTimeoutMs(), TimeUnit.MILLISECONDS))
                .setResponseTimeout(Timeout.of(timeoutMs, TimeUnit.MILLISECONDS))
                .setRedirectsEnabled(false)
                .build());
        try {
            return httpClient.execute(request, response -> toResult(response, started));
        } catch (Exception ex) {
            int latency = latencyMs(started);
            String code = classify(ex);
            log.info("Outbound POST failed host={} errorCode={} latencyMs={}", uri.getHost(), code, latency);
            return HttpPostResult.fail(null, code, ex.getClass().getSimpleName(), latency);
        }
    }

    private HttpPostResult toResult(ClassicHttpResponse response, long started) {
        int latency = latencyMs(started);
        int status = response.getCode();
        EntityUtils.consumeQuietly(response.getEntity());
        if (status >= 200 && status < 300) {
            return HttpPostResult.ok(status, latency);
        }
        if (status >= 300 && status < 400) {
            return HttpPostResult.fail(status, ErrorCodes.REDIRECT_DISALLOWED, "HTTP " + status, latency);
        }
        return HttpPostResult.fail(status, ErrorCodes.HTTP_STATUS, "HTTP " + status, latency);
    }

    private static String classify(Exception ex) {
        String name = ex.getClass().getName().toLowerCase();
        String message = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase();
        if (name.contains("timeout") || message.contains("timed out") || message.contains("timeout")) {
            return ErrorCodes.TIMEOUT;
        }
        if (name.contains("ssl") || name.contains("tls") || message.contains("pkix") || message.contains("handshake")) {
            return ErrorCodes.SSL;
        }
        return ErrorCodes.CONNECTION;
    }

    private static int latencyMs(long startedNanos) {
        return (int) Math.max(0, (System.nanoTime() - startedNanos) / 1_000_000L);
    }
}
