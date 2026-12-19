package com.webhook.platform.delivery.http;

import java.net.URI;
import java.util.Map;

public interface CustomerHttpClient {

    HttpPostResult post(URI uri, String jsonBody, Map<String, String> headers, int timeoutMs);
}
