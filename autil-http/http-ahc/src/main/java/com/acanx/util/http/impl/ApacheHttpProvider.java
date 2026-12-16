package com.acanx.util.http.impl;

import com.acanx.annotation.Alpha;
import com.acanx.util.http.HRequest;
import com.acanx.util.http.HResponse;
import com.acanx.util.http.HttpCapability;
import com.acanx.util.http.HttpClientConfig;
import com.acanx.util.http.HttpException;
import com.acanx.util.http.HttpHeaderUtil;
import com.acanx.util.http.HttpProvider;
import com.acanx.util.http.HttpRequestUtil;
import com.acanx.util.http.HttpResponseUtil;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.ClientTlsStrategyBuilder;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.ParseException;
import org.apache.hc.core5.http.ProtocolVersion;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@link HttpProvider} 的 Apache HttpClient 5 实现
 *
 * <p>提供者名称 {@code apache}，优先级 300。首版基于 classic 同步客户端，
 * 依赖连接池配置；不声明 HTTP/2 与原生异步能力。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public class ApacheHttpProvider implements HttpProvider {

    private static final String PROVIDER_NAME = "apache";
    private static final int PRIORITY = 300;
    private static final Object CLIENT_LOCK = new Object();

    private volatile HttpClientConfig config;

    private volatile CloseableHttpClient client;

    @Override
    public String getProviderName() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public int getPriority() {
        return PRIORITY;
    }

    @Override
    public boolean supports(HttpCapability capability) {
        if (capability == null) {
            return false;
        }
        return switch (capability) {
            case CONNECTION_POOL, PROXY, CUSTOM_SSL, REDIRECT -> true;
            default -> false;
        };
    }

    @Override
    public void configure(HttpClientConfig config) {
        synchronized (CLIENT_LOCK) {
            this.config = config;
            closeQuietly(this.client);
            this.client = null;
        }
    }

    @Override
    public HResponse send(HRequest request) {
        URI uri = HttpRequestUtil.resolveUri(request);
        String method = HttpRequestUtil.resolveMethod(request);
        HttpClientConfig cfg = this.config;
        HttpUriRequestBase httpRequest = buildHttpRequest(request, uri, method, cfg);
        applyRequestConfig(httpRequest, request, cfg);
        try {
            return client().execute(httpRequest, this::toResponse);
        } catch (Exception e) {
            return HttpResponseUtil.errorResponse(e);
        }
    }

    /**
     * 构建 Apache 请求对象
     *
     * @param request 请求对象
     * @param uri     完整请求 URI
     * @param method  HTTP 方法
     * @param cfg     客户端配置
     * @return Apache 请求对象
     */
    private HttpUriRequestBase buildHttpRequest(HRequest request, URI uri, String method, HttpClientConfig cfg) {
        HttpUriRequestBase httpRequest = new HttpUriRequestBase(method, uri);
        applyHeaders(httpRequest, HttpHeaderUtil.buildRequestHeaders(
                request, cfg != null ? cfg.getEffectiveDefaultHeaders() : null));
        applyBody(httpRequest, request, method);
        return httpRequest;
    }

    /**
     * 写入请求头
     *
     * @param httpRequest 请求对象
     * @param headers     合并后的请求头
     */
    private void applyHeaders(HttpUriRequestBase httpRequest, Map<String, List<String>> headers) {
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            for (String value : entry.getValue()) {
                if (value != null) {
                    httpRequest.addHeader(entry.getKey(), value);
                }
            }
        }
    }

    /**
     * 设置请求体（字节体优先于字符串体，不携带体的方法忽略）
     *
     * @param httpRequest 请求对象
     * @param request     原始请求
     * @param method      HTTP 方法
     */
    private void applyBody(HttpUriRequestBase httpRequest, HRequest request, String method) {
        if (!HttpHeaderUtil.isBodyAllowed(method)) {
            return;
        }
        byte[] bodyBytes = request.getBodyBytes();
        if (bodyBytes != null && bodyBytes.length > 0) {
            httpRequest.setEntity(new ByteArrayEntity(bodyBytes, (ContentType) null));
            return;
        }
        String body = request.getBody();
        if (body != null && !body.isBlank()) {
            httpRequest.setEntity(new StringEntity(body, StandardCharsets.UTF_8));
        }
    }

    /**
     * 将 Apache 响应转换为 {@link HResponse}
     *
     * @param response Apache 响应
     * @return HResponse
     * @throws IOException    IO异常
     * @throws ParseException 解析异常
     */
    private HResponse toResponse(ClassicHttpResponse response) throws IOException, ParseException {
        HResponse result = new HResponse();
        ProtocolVersion version = response.getVersion();
        result.setVersionSchema(version != null && version.getMajor() >= 2 ? 2 : 11);
        result.setStatusCode(response.getCode());
        Map<String, List<String>> headerMap = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Header header : response.getHeaders()) {
            headerMap.computeIfAbsent(header.getName(), key -> new ArrayList<>()).add(header.getValue());
        }
        result.setHeaders(HttpHeaderUtil.toMultiValueHeaders(headerMap));
        result.setHeader(HttpHeaderUtil.toSingleValueHeaders(headerMap));
        HttpEntity entity = response.getEntity();
        if (entity != null) {
            result.setBody(EntityUtils.toString(entity, StandardCharsets.UTF_8));
        }
        result.setError(false);
        return result;
    }

    @Override
    public void close() {
        synchronized (CLIENT_LOCK) {
            closeQuietly(this.client);
            this.client = null;
        }
    }

    /**
     * 获取（或创建）Apache HttpClient
     *
     * @return CloseableHttpClient
     */
    private CloseableHttpClient client() {
        CloseableHttpClient current = client;
        if (current != null) {
            return current;
        }
        synchronized (CLIENT_LOCK) {
            current = client;
            if (current == null) {
                current = createClient();
                client = current;
            }
            return current;
        }
    }

    /**
     * 按当前配置创建 Apache HttpClient
     *
     * @return CloseableHttpClient
     */
    private CloseableHttpClient createClient() {
        HttpClientConfig cfg = config;
        int connectTimeoutMs = cfg != null && cfg.getConnectTimeoutMs() > 0
                ? cfg.getConnectTimeoutMs() : HttpClientConfig.DEFAULT_CONNECT_TIMEOUT_MS;
        int readTimeoutMs = cfg != null && cfg.getReadTimeoutMs() > 0
                ? cfg.getReadTimeoutMs() : HttpClientConfig.DEFAULT_READ_TIMEOUT_MS;

        ConnectionConfig.Builder connectionBuilder = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.ofMilliseconds(connectTimeoutMs))
                .setSocketTimeout(Timeout.ofMilliseconds(readTimeoutMs));
        if (cfg != null && cfg.getKeepAliveMinutes() > 0) {
            connectionBuilder.setTimeToLive(TimeValue.ofMinutes(cfg.getKeepAliveMinutes()));
        }
        PoolingHttpClientConnectionManagerBuilder managerBuilder = PoolingHttpClientConnectionManagerBuilder.create()
                .setDefaultConnectionConfig(connectionBuilder.build());
        if (cfg != null && cfg.getMaxConnections() > 0) {
            managerBuilder.setMaxConnTotal(cfg.getMaxConnections());
        }
        if (cfg != null && cfg.getMaxConnectionsPerRoute() > 0) {
            managerBuilder.setMaxConnPerRoute(cfg.getMaxConnectionsPerRoute());
        }
        applyTls(managerBuilder, cfg);
        PoolingHttpClientConnectionManager connectionManager = managerBuilder.build();

        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.ofMilliseconds(connectTimeoutMs))
                .setResponseTimeout(Timeout.ofMilliseconds(readTimeoutMs))
                .setRedirectsEnabled(redirectsEnabled(cfg))
                .build();

        HttpClientBuilder builder = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig);
        if (cfg == null || !cfg.isRetryOnConnectionFailure()) {
            builder.disableAutomaticRetries();
        }
        if (cfg != null && cfg.getProxyHost() != null && !cfg.getProxyHost().isBlank() && cfg.getProxyPort() > 0) {
            builder.setProxy(new HttpHost("http", cfg.getProxyHost(), cfg.getProxyPort()));
        }
        return builder.build();
    }

    /**
     * 应用 TLS 配置（SSLContext / TrustManager / HostnameVerifier）
     *
     * @param managerBuilder 连接池构建器
     * @param cfg            客户端配置
     */
    private void applyTls(PoolingHttpClientConnectionManagerBuilder managerBuilder, HttpClientConfig cfg) {
        if (cfg == null) {
            return;
        }
        SSLContext sslContext = cfg.getSslContext();
        if (sslContext == null && cfg.getTrustManager() != null) {
            sslContext = buildSslContext(cfg.getTrustManager());
        }
        if (sslContext == null && cfg.getHostnameVerifier() == null) {
            return;
        }
        ClientTlsStrategyBuilder tlsBuilder = ClientTlsStrategyBuilder.create();
        if (sslContext != null) {
            tlsBuilder.setSslContext(sslContext);
        }
        if (cfg.getHostnameVerifier() != null) {
            tlsBuilder.setHostnameVerifier(cfg.getHostnameVerifier());
        }
        managerBuilder.setTlsSocketStrategy(tlsBuilder.buildClassic());
    }

    /**
     * 基于 TrustManager 构建 SSLContext
     *
     * @param trustManager 信任管理器
     * @return SSLContext
     */
    private SSLContext buildSslContext(javax.net.ssl.X509TrustManager trustManager) {
        try {
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new TrustManager[]{trustManager}, new SecureRandom());
            return sslContext;
        } catch (GeneralSecurityException e) {
            throw new HttpException("初始化SSL上下文失败: " + e.getMessage(), e);
        }
    }

    /**
     * 应用单次请求的超时与重定向覆盖
     *
     * @param httpRequest 请求对象
     * @param request     原始请求
     * @param cfg         客户端配置
     */
    private void applyRequestConfig(HttpUriRequestBase httpRequest, HRequest request, HttpClientConfig cfg) {
        if (request.getReadTimeout() <= 0 && request.getConnectTimeout() <= 0) {
            return;
        }
        int readTimeoutMs = resolveReadTimeout(request, cfg);
        RequestConfig.Builder requestConfigBuilder = RequestConfig.custom()
                .setResponseTimeout(Timeout.ofMilliseconds(readTimeoutMs))
                .setRedirectsEnabled(redirectsEnabled(cfg));
        if (request.getConnectTimeout() > 0) {
            requestConfigBuilder.setConnectTimeout(Timeout.ofMilliseconds(request.getConnectTimeout()));
        }
        httpRequest.setConfig(requestConfigBuilder.build());
    }

    /**
     * 解析单次请求的响应超时（请求值优先，其次配置，最后内置默认）
     *
     * @param request 请求对象
     * @param cfg     客户端配置
     * @return 响应超时（毫秒）
     */
    private int resolveReadTimeout(HRequest request, HttpClientConfig cfg) {
        if (request.getReadTimeout() > 0) {
            return request.getReadTimeout();
        }
        if (cfg != null && cfg.getReadTimeoutMs() > 0) {
            return cfg.getReadTimeoutMs();
        }
        return HttpClientConfig.DEFAULT_READ_TIMEOUT_MS;
    }

    /**
     * 解析是否启用重定向
     *
     * @param cfg 客户端配置
     * @return 是否启用
     */
    private boolean redirectsEnabled(HttpClientConfig cfg) {
        if (cfg == null || cfg.getRedirectPolicy() == null) {
            return true;
        }
        return cfg.getRedirectPolicy() != com.acanx.util.http.HttpRedirectPolicy.NEVER;
    }

    /**
     * 静默关闭客户端
     *
     * @param closeable 客户端，可为 null
     */
    private void closeQuietly(CloseableHttpClient closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Exception ignored) {
            // 忽略关闭异常
        }
    }
}
