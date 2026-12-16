package com.acanx.util.http;

import com.acanx.annotation.Alpha;
import com.acanx.c.HTTPConst;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLContext;
import javax.net.ssl.X509TrustManager;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * HTTP 客户端通用配置
 *
 * <p>承载跨框架的通用配置项，由 {@link HttpProvider#configure(HttpClientConfig)}
 * 下发到各实现。未设置项使用本类默认值，语义与 {@code JSONConfig} 的「增量覆盖」一致。</p>
 *
 * <p>配置优先级：单次请求字段（{@link HRequest}）覆盖本配置，本配置覆盖实现内置默认值。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public class HttpClientConfig {

    /** 默认连接超时（毫秒） */
    public static final int DEFAULT_CONNECT_TIMEOUT_MS = 10000;

    /** 默认读取/响应超时（毫秒） */
    public static final int DEFAULT_READ_TIMEOUT_MS = 15000;

    private int connectTimeoutMs = DEFAULT_CONNECT_TIMEOUT_MS;
    private int readTimeoutMs = DEFAULT_READ_TIMEOUT_MS;
    private HttpRedirectPolicy redirectPolicy = HttpRedirectPolicy.NORMAL;
    private String proxyHost;
    private int proxyPort;
    private SSLContext sslContext;
    private X509TrustManager trustManager;
    private HostnameVerifier hostnameVerifier;
    private int maxConnections;
    private int maxConnectionsPerRoute;
    private int keepAliveMinutes;
    private HttpVersion httpVersion = HttpVersion.HTTP_1_1;
    private Map<String, String> defaultHeaders = new LinkedHashMap<>();
    private String userAgent;
    private boolean retryOnConnectionFailure = false;

    /**
     * 构造函数
     */
    public HttpClientConfig() {
        // 默认配置实例；推荐使用 builder() 构建并按需覆盖配置项
    }

    /**
     * 创建 Builder
     *
     * @return Builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 默认配置
     *
     * @return 默认配置实例
     */
    public static HttpClientConfig defaults() {
        return builder().build();
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public HttpRedirectPolicy getRedirectPolicy() {
        return redirectPolicy;
    }

    public String getProxyHost() {
        return proxyHost;
    }

    public int getProxyPort() {
        return proxyPort;
    }

    public SSLContext getSslContext() {
        return sslContext;
    }

    public X509TrustManager getTrustManager() {
        return trustManager;
    }

    public HostnameVerifier getHostnameVerifier() {
        return hostnameVerifier;
    }

    public int getMaxConnections() {
        return maxConnections;
    }

    public int getMaxConnectionsPerRoute() {
        return maxConnectionsPerRoute;
    }

    public int getKeepAliveMinutes() {
        return keepAliveMinutes;
    }

    public HttpVersion getHttpVersion() {
        return httpVersion;
    }

    public Map<String, String> getDefaultHeaders() {
        return defaultHeaders;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public boolean isRetryOnConnectionFailure() {
        return retryOnConnectionFailure;
    }

    /**
     * 获取生效的默认请求头
     *
     * <p>在 {@link #getDefaultHeaders()} 基础上补充 {@code User-Agent}：
     * 仅当未显式设置同名头（忽略大小写）且 {@link #getUserAgent()} 非空白时加入。</p>
     *
     * @return 生效的默认请求头（副本）
     */
    public Map<String, String> getEffectiveDefaultHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        if (defaultHeaders != null) {
            headers.putAll(defaultHeaders);
        }
        if (userAgent != null && !userAgent.isBlank()) {
            boolean exists = headers.keySet().stream().anyMatch(key -> HTTPConst.USER_AGENT.equalsIgnoreCase(key));
            if (!exists) {
                headers.put(HTTPConst.USER_AGENT, userAgent);
            }
        }
        return headers;
    }

    /**
     * Builder
     */
    public static class Builder {
        private final HttpClientConfig config = new HttpClientConfig();

        public Builder connectTimeoutMs(int connectTimeoutMs) {
            config.connectTimeoutMs = connectTimeoutMs;
            return this;
        }

        public Builder readTimeoutMs(int readTimeoutMs) {
            config.readTimeoutMs = readTimeoutMs;
            return this;
        }

        public Builder redirectPolicy(HttpRedirectPolicy redirectPolicy) {
            config.redirectPolicy = redirectPolicy;
            return this;
        }

        public Builder proxy(String host, int port) {
            config.proxyHost = host;
            config.proxyPort = port;
            return this;
        }

        public Builder proxyHost(String proxyHost) {
            config.proxyHost = proxyHost;
            return this;
        }

        public Builder proxyPort(int proxyPort) {
            config.proxyPort = proxyPort;
            return this;
        }

        public Builder sslContext(SSLContext sslContext) {
            config.sslContext = sslContext;
            return this;
        }

        public Builder trustManager(X509TrustManager trustManager) {
            config.trustManager = trustManager;
            return this;
        }

        public Builder hostnameVerifier(HostnameVerifier hostnameVerifier) {
            config.hostnameVerifier = hostnameVerifier;
            return this;
        }

        public Builder maxConnections(int maxConnections) {
            config.maxConnections = maxConnections;
            return this;
        }

        public Builder maxConnectionsPerRoute(int maxConnectionsPerRoute) {
            config.maxConnectionsPerRoute = maxConnectionsPerRoute;
            return this;
        }

        public Builder keepAliveMinutes(int keepAliveMinutes) {
            config.keepAliveMinutes = keepAliveMinutes;
            return this;
        }

        public Builder httpVersion(HttpVersion httpVersion) {
            config.httpVersion = httpVersion;
            return this;
        }

        public Builder defaultHeaders(Map<String, String> defaultHeaders) {
            config.defaultHeaders = defaultHeaders == null ? new LinkedHashMap<>() : new LinkedHashMap<>(defaultHeaders);
            return this;
        }

        public Builder userAgent(String userAgent) {
            config.userAgent = userAgent;
            return this;
        }

        public Builder retryOnConnectionFailure(boolean retryOnConnectionFailure) {
            config.retryOnConnectionFailure = retryOnConnectionFailure;
            return this;
        }

        public HttpClientConfig build() {
            return config;
        }
    }
}
