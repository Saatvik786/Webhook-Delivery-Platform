package com.webhook.platform.delivery.support;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.webhook.platform.delivery.http.CustomerHttpClient;
import com.webhook.platform.delivery.http.ErrorCodes;
import com.webhook.platform.delivery.http.HttpPostResult;

public class FakeCustomerHttpClient implements CustomerHttpClient {

    public record PostedRequest(URI uri, String body, Map<String, String> headers, int timeoutMs) {
    }

    private final List<PostedRequest> posts = new CopyOnWriteArrayList<>();
    private final AtomicInteger status = new AtomicInteger(200);
    private volatile CountDownLatch block;

    public List<PostedRequest> posts() {
        return posts;
    }

    public void setStatus(int httpStatus) {
        this.status.set(httpStatus);
    }

    public void blockOn(CountDownLatch latch) {
        this.block = latch;
    }

    @Override
    public HttpPostResult post(URI uri, String jsonBody, Map<String, String> headers, int timeoutMs) {
        posts.add(new PostedRequest(uri, jsonBody, Map.copyOf(headers), timeoutMs));
        CountDownLatch latch = this.block;
        if (latch != null) {
            try {
                latch.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        int code = status.get();
        if (code >= 200 && code < 300) {
            return HttpPostResult.ok(code, 3);
        }
        if (code >= 300 && code < 400) {
            return HttpPostResult.fail(code, ErrorCodes.REDIRECT_DISALLOWED, "HTTP " + code, 3);
        }
        return HttpPostResult.fail(code, ErrorCodes.HTTP_STATUS, "HTTP " + code, 3);
    }
}
