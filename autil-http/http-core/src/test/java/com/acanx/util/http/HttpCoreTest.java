package com.acanx.util.http;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * http-core 契约、配置与工具类单元测试
 *
 * @author ACANX
 * @since 1.3.2
 */
class HttpCoreTest {

    @AfterEach
    void resetProviders() {
        System.clearProperty(HttpProviders.PROVIDER_PROPERTY);
        HttpProviders.reload();
    }

    @Test
    void toSingleAndMultiValueHeaders() {
        Map<String, List<String>> raw = new LinkedHashMap<>();
        raw.put("X-Single", List.of("one"));
        raw.put("Set-Cookie", Arrays.asList("a=1", "b=2"));
        Map<String, String> single = HttpHeaderUtil.toSingleValueHeaders(raw);
        Map<String, List<String>> multi = HttpHeaderUtil.toMultiValueHeaders(raw);
        assertEquals("one", single.get("X-Single"));
        assertEquals("one", single.get("x-single"));
        assertFalse(single.containsKey("Set-Cookie"));
        assertEquals(2, multi.get("Set-Cookie").size());
        assertFalse(multi.containsKey("X-Single"));
    }

    @Test
    void bodyAllowedRules() {
        assertFalse(HttpHeaderUtil.isBodyAllowed("GET"));
        assertFalse(HttpHeaderUtil.isBodyAllowed("get"));
        assertFalse(HttpHeaderUtil.isBodyAllowed("HEAD"));
        assertFalse(HttpHeaderUtil.isBodyAllowed("DELETE"));
        assertTrue(HttpHeaderUtil.isBodyAllowed("POST"));
        assertTrue(HttpHeaderUtil.isBodyAllowed("PUT"));
        assertTrue(HttpHeaderUtil.isBodyAllowed("PATCH"));
    }

    @Test
    void buildRequestHeadersMergeOrder() {
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put("X-Default", "d");
        defaults.put("Content-Type", "text/plain");
        HRequest request = HRequest.builder()
                .header(new LinkedHashMap<>(Map.of("Content-Type", "application/json")))
                .headers(new LinkedHashMap<>(Map.of("X-Multi", Arrays.asList("v1", "v2"))))
                .cookies(new LinkedHashMap<>(Map.of("uid", "1")))
                .build();
        Map<String, List<String>> headers = HttpHeaderUtil.buildRequestHeaders(request, defaults);
        assertEquals(List.of("d"), headers.get("X-Default"));
        assertEquals(List.of("application/json"), headers.get("Content-Type"));
        assertEquals(Arrays.asList("v1", "v2"), headers.get("X-Multi"));
        assertTrue(headers.containsKey("Cookie"));
    }

    @Test
    void urlBuildFullUrl() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("q", "中文 空格");
        String url = HttpUrlUtil.buildFullUrl("http://example.com/api", params);
        assertTrue(url.startsWith("http://example.com/api?q="), url);
        assertTrue(url.contains("+"), url);
        assertEquals("http://example.com/api", HttpUrlUtil.buildFullUrl("http://example.com/api", null));
    }

    @Test
    void configDefaultsAndBuilder() {
        HttpClientConfig defaults = HttpClientConfig.defaults();
        assertEquals(10000, defaults.getConnectTimeoutMs());
        assertEquals(15000, defaults.getReadTimeoutMs());
        assertEquals(HttpRedirectPolicy.NORMAL, defaults.getRedirectPolicy());
        assertEquals(HttpVersion.HTTP_1_1, defaults.getHttpVersion());
        assertFalse(defaults.isRetryOnConnectionFailure());

        HttpClientConfig config = HttpClientConfig.builder()
                .connectTimeoutMs(1000)
                .readTimeoutMs(2000)
                .redirectPolicy(HttpRedirectPolicy.NEVER)
                .proxy("127.0.0.1", 8080)
                .maxConnections(10)
                .maxConnectionsPerRoute(5)
                .keepAliveMinutes(2)
                .httpVersion(HttpVersion.HTTP_2)
                .userAgent("AUtil-Test")
                .retryOnConnectionFailure(true)
                .build();
        assertEquals(1000, config.getConnectTimeoutMs());
        assertEquals(2000, config.getReadTimeoutMs());
        assertEquals(HttpRedirectPolicy.NEVER, config.getRedirectPolicy());
        assertEquals("127.0.0.1", config.getProxyHost());
        assertEquals(8080, config.getProxyPort());
        assertEquals(10, config.getMaxConnections());
        assertEquals(5, config.getMaxConnectionsPerRoute());
        assertEquals(2, config.getKeepAliveMinutes());
        assertEquals(HttpVersion.HTTP_2, config.getHttpVersion());
        assertTrue(config.isRetryOnConnectionFailure());
        assertEquals("AUtil-Test", config.getEffectiveDefaultHeaders().get("User-Agent"));
    }

    @Test
    void versionMapper() {
        assertEquals(HttpVersion.HTTP_2, HttpVersionMapper.fromJdk(HttpClient.Version.HTTP_2));
        assertEquals(HttpVersion.HTTP_1_1, HttpVersionMapper.fromJdk(HttpClient.Version.HTTP_1_1));
        assertEquals(HttpVersion.HTTP_1_1, HttpVersionMapper.fromJdk(null));
        assertEquals(HttpClient.Version.HTTP_2, HttpVersionMapper.toJdk(HttpVersion.HTTP_2));
        assertEquals(2, HttpVersionMapper.toSchema(HttpVersion.HTTP_2));
        assertEquals(11, HttpVersionMapper.toSchema(HttpVersion.HTTP_1_1));
        assertEquals(HttpVersion.HTTP_2, HttpVersionMapper.fromSchema(2));
    }

    @Test
    void errorResponseFillsFields() {
        HResponse response = HttpResponseUtil.errorResponse(new IllegalStateException("boom"));
        assertTrue(response.isError());
        assertEquals("boom", response.getErrorMessage());
        assertNotNull(response.getStackTrace());
        assertTrue(response.getStackTrace().contains("HttpCoreTest"));
    }

    @Test
    void noProviderThrowsIllegalStateException() {
        HttpProviders.reload();
        assertTrue(HttpProviders.availableProviders().isEmpty());
        assertThrows(IllegalStateException.class, HttpProviders::get);
    }

    @Test
    void explicitMissingProviderThrowsHttpException() {
        HttpProviders.reload();
        System.setProperty(HttpProviders.PROVIDER_PROPERTY, "not-exists");
        assertThrows(HttpException.class, HttpProviders::get);
    }
}
