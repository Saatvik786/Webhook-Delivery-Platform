package com.webhook.platform.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.ServletException;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class GatewayOriginFilterTest {

    private static final String SECRET = "test-gateway-origin-secret";

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withUserConfiguration(GatewayOriginFilter.class);

    private final GatewayOriginFilter filter = new GatewayOriginFilter(SECRET);

    // --- enabling and configuration ---

    @Test
    void disabledByDefault() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(GatewayOriginFilter.class));
    }

    @Test
    void disabledWhenPropertyIsFalseEvenWithSecret() {
        contextRunner
                .withPropertyValues("platform.gateway-origin.enabled=false", "GATEWAY_ORIGIN_SECRET=" + SECRET)
                .run(context -> assertThat(context).doesNotHaveBean(GatewayOriginFilter.class));
    }

    @Test
    void enabledWithSecretFromEnvironmentVariableName() {
        contextRunner
                .withPropertyValues("platform.gateway-origin.enabled=true", "GATEWAY_ORIGIN_SECRET=" + SECRET)
                .run(context -> assertThat(context).hasSingleBean(GatewayOriginFilter.class));
    }

    @Test
    void enabledWithoutSecretFailsStartup() {
        contextRunner
                .withPropertyValues("platform.gateway-origin.enabled=true")
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("GATEWAY_ORIGIN_SECRET"));
    }

    @Test
    void enabledWithBlankSecretFailsStartup() {
        contextRunner
                .withPropertyValues("platform.gateway-origin.enabled=true", "GATEWAY_ORIGIN_SECRET=   ")
                .run(context -> assertThat(context).hasFailed());
    }

    // --- header checks ---

    @Test
    void missingHeaderIsRejected() throws Exception {
        Result result = run(request("GET", "/api/v1/endpoints"));
        assertRejected(result);
    }

    @Test
    void incorrectHeaderIsRejected() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/endpoints");
        request.addHeader(GatewayOriginFilter.HEADER, "wrong-secret");
        assertRejected(run(request));
    }

    @Test
    void forgedHeaderVariantsAreRejected() throws Exception {
        for (String forged : new String[] {"", " " + SECRET, SECRET + " ", SECRET.toUpperCase(), SECRET + "x",
                SECRET.substring(0, SECRET.length() - 1)}) {
            MockHttpServletRequest request = request("POST", "/api/v1/auth/login");
            request.addHeader(GatewayOriginFilter.HEADER, forged);
            assertRejected(run(request));
        }
    }

    @Test
    void validHeaderIsAccepted() throws Exception {
        MockHttpServletRequest request = request("POST", "/api/v1/auth/login");
        request.addHeader(GatewayOriginFilter.HEADER, SECRET);
        Result result = run(request);
        assertThat(result.chain().getRequest()).isNotNull();
        assertThat(result.response().getStatus()).isEqualTo(200);
    }

    @Test
    void rejectionBodyDoesNotRevealTheSecret() throws Exception {
        Result result = run(request("GET", "/api/v1/events"));
        assertThat(result.response().getContentAsString()).doesNotContain(SECRET);
        assertThat(result.response().getContentType()).isEqualTo("application/problem+json");
    }

    // --- exemptions ---

    @Test
    void healthAndInfoAreExemptForReads() throws Exception {
        for (String method : new String[] {"GET", "HEAD"}) {
            for (String path : new String[] {"/actuator/health", "/actuator/info"}) {
                Result result = run(request(method, path));
                assertThat(result.chain().getRequest()).as(method + " " + path).isNotNull();
            }
        }
    }

    @Test
    void otherActuatorPathsAndMethodsAreNotExempt() throws Exception {
        assertRejected(run(request("POST", "/actuator/health")));
        assertRejected(run(request("GET", "/actuator/health/db")));
        assertRejected(run(request("GET", "/actuator/env")));
        assertRejected(run(request("GET", "/actuator")));
    }

    @Test
    void internalPathsAreLeftToTheirOwnProtection() throws Exception {
        Result result = run(request("POST", "/internal/api-keys/resolve"));
        assertThat(result.chain().getRequest()).isNotNull();
    }

    @Test
    void exemptionUsesTheNormalizedPathNotTheRawUri() throws Exception {
        MockHttpServletRequest traversal = request("GET", "/api/v1/endpoints");
        traversal.setRequestURI("/internal/../api/v1/endpoints");
        assertRejected(run(traversal));

        MockHttpServletRequest disguised = request("GET", "/api/v1/endpoints");
        disguised.setRequestURI("/actuator/health/../../api/v1/endpoints");
        assertRejected(run(disguised));
    }

    @Test
    void pathParametersAndEncodingDoNotQualifyForExemption() throws Exception {
        MockHttpServletRequest withParam = request("GET", "/actuator/health");
        withParam.setRequestURI("/actuator/health;x=y");
        assertRejected(run(withParam));

        MockHttpServletRequest encoded = request("GET", "/actuator/info");
        encoded.setRequestURI("/actuator/%69nfo");
        assertRejected(run(encoded));

        MockHttpServletRequest internalWithParam = request("POST", "/internal/api-keys/resolve");
        internalWithParam.setRequestURI("/internal;x=y/api-keys/resolve");
        assertRejected(run(internalWithParam));
    }

    // --- helpers ---

    private static MockHttpServletRequest request(String method, String servletPath) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, servletPath);
        request.setServletPath(servletPath);
        return request;
    }

    private Result run(MockHttpServletRequest request) throws ServletException, IOException {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return new Result(response, chain);
    }

    private static void assertRejected(Result result) throws IOException {
        assertThat(result.response().getStatus()).isEqualTo(403);
        assertThat(result.chain().getRequest()).as("request must not reach the next filter").isNull();
    }

    private record Result(MockHttpServletResponse response, MockFilterChain chain) {
    }
}
