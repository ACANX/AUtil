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
import com.acanx.util.http.HttpVersion;
import com.acanx.util.http.HttpVersionMapper;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.ConnectionPool;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * {@link HttpProvider} 的 OkHttp 实现
 *
 * <p>提供者名称 {@code okhttp}，优先级 200。支持 HTTP/2（TLS）、原生异步、
 * 连接池、代理、自定义 SSL 与重定向。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public class OkHttpProvider implements HttpProvider {

    private static final String PROVIDER_NAME = "okhttp";
    private static final int PRIORITY = 200;
    private static final Object CLIENT_LOCK = new Object();

    private volatile HttpClientConfig config;

    private volatile OkHttpClient client;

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
        switch (capability) {
            case HTTP_2:
            case ASYNC:
            case CONNECTION_POOL:
            case PROXY:
            case CUSTOM_SSL:
            case REDIRECT:
                return true;
            default:
                return false;
        }
    }

    @Override
    public void configure(HttpClientConfig config) {
        synchronized (CLIENT_LOCK) {
            this.config = config;
            shutdownQuietly(this.client);
            this.client = null;
        }
    }

    @Override
    public HResponse send(HRequest request) {
        OkHttpClient callClient = resolveClient(request);
        Request okRequest = buildRequest(request, config);
        try {
            Call call = callClient.newCall(okRequest);
            try (Response response = call.execute()) {
                return toResponse(response);
            }
        } catch (IOException e) {
            return HttpResponseUtil.errorResponse(e);
        } catch (Exception e) {
            return HttpResponseUtil.errorResponse(e);
        }
    }

    @Override
    public CompletableFuture<HResponse> sendAsync(HRequest request) {
        OkHttpClient callClient = resolveClient(request);
        Request okRequest = buildRequest(request, config);
        CompletableFuture<HResponse> future = new CompletableFuture<>();
        callClient.newCall(okRequest).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                future.complete(HttpResponseUtil.errorResponse(e));
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (Response closable = response) {
                    future.complete(toResponse(closable));
                } catch (Exception e) {
                    future.complete(HttpResponseUtil.errorResponse(e));
                }
            }
        });
        return future;
    }

    @Override
    public void close() {
        synchronized (CLIENT_LOCK) {
            shutdownQuietly(this.client);
            this.client = null;
        }
    }

    /**
     * 解析本次请求使用的 OkHttpClient（按需派生以覆盖单次请求超时与协议版本）
     *
     * @param request 请求对象
     * @return OkHttpClient
     */
    private OkHttpClient resolveClient(HRequest request) {
        OkHttpClient base = client();
        HttpClientConfig cfg = this.config;
        HttpVersion version = request != null && request.getHttpVersion() != null
                ? HttpVersionMapper.fromJdk(request.getHttpVersion())
                : (cfg != null && cfg.getHttpVersion() != null ? cfg.getHttpVersion() : HttpVersion.HTTP_1_1);
        boolean timeoutOverride = request != null && (request.getConnectTimeout() > 0 || request.getReadTimeout() > 0);
        if (!timeoutOverride && protocolsOf(base).equals(protocols(version))) {
            return base;
        }
        OkHttpClient.Builder derived = base.newBuilder().protocols(protocols(version));
        if (request.getConnectTimeout() > 0) {
            derived.connectTimeout(request.getConnectTimeout(), TimeUnit.MILLISECONDS);
        }
        if (request.getReadTimeout() > 0) {
            derived.readTimeout(request.getReadTimeout(), TimeUnit.MILLISECONDS);
        }
        return derived.build();
    }

    /**
     * 获取（或创建）OkHttpClient
     *
     * @return OkHttpClient
     */
    private OkHttpClient client() {
        OkHttpClient current = client;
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
     * 按当前配置创建 OkHttpClient
     *
     * @return OkHttpClient
     */
    private OkHttpClient createClient() {
        HttpClientConfig cfg = config;
        int connectTimeoutMs = cfg != null && cfg.getConnectTimeoutMs() > 0
                ? cfg.getConnectTimeoutMs() : HttpClientConfig.DEFAULT_CONNECT_TIMEOUT_MS;
        int readTimeoutMs = cfg != null && cfg.getReadTimeoutMs() > 0
                ? cfg.getReadTimeoutMs() : HttpClientConfig.DEFAULT_READ_TIMEOUT_MS;
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
                .protocols(protocols(cfg != null && cfg.getHttpVersion() != null
                        ? cfg.getHttpVersion() : HttpVersion.HTTP_1_1));
        boolean redirects = cfg == null || cfg.getRedirectPolicy() == null
                || cfg.getRedirectPolicy() != com.acanx.util.http.HttpRedirectPolicy.NEVER;
        builder.followRedirects(redirects).followSslRedirects(redirects);
        if (cfg != null) {
            if (cfg.getProxyHost() != null && !cfg.getProxyHost().isBlank() && cfg.getProxyPort() > 0) {
                builder.proxy(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(cfg.getProxyHost(), cfg.getProxyPort())));
            }
            if (cfg.getMaxConnections() > 0 || cfg.getKeepAliveMinutes() > 0) {
                int maxIdle = cfg.getMaxConnections() > 0 ? cfg.getMaxConnections() : 5;
                int keepAlive = cfg.getKeepAliveMinutes() > 0 ? cfg.getKeepAliveMinutes() : 5;
                builder.connectionPool(new ConnectionPool(maxIdle, keepAlive, TimeUnit.MINUTES));
            }
            applySsl(builder, cfg);
            builder.retryOnConnectionFailure(cfg.isRetryOnConnectionFailure());
        }
        return builder.build();
    }

    /**
     * 应用 SSL 配置
     *
     * @param builder OkHttpClient Builder
     * @param cfg     客户端配置
     */
    private void applySsl(OkHttpClient.Builder builder, HttpClientConfig cfg) {
        SSLContext sslContext = cfg.getSslContext();
        X509TrustManager trustManager = cfg.getTrustManager();
        if (sslContext == null && trustManager != null) {
            sslContext = buildSslContext(trustManager);
        }
        if (sslContext != null) {
            if (trustManager == null) {
                trustManager = new PassThroughX509TrustManager();
            }
            builder.sslSocketFactory(sslContext.getSocketFactory(), trustManager);
        }
        if (cfg.getHostnameVerifier() != null) {
            builder.hostnameVerifier(cfg.getHostnameVerifier());
        }
    }

    /**
     * 基于 TrustManager 构建 SSLContext
     *
     * @param trustManager 信任管理器
     * @return SSLContext
     */
    private SSLContext buildSslContext(X509TrustManager trustManager) {
        try {
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new TrustManager[]{trustManager}, new SecureRandom());
            return sslContext;
        } catch (GeneralSecurityException e) {
            throw new HttpException("初始化SSL上下文失败: " + e.getMessage(), e);
        }
    }

    /**
     * 构建 OkHttp 请求对象
     *
     * @param request 请求对象
     * @param cfg     客户端配置
     * @return OkHttp 请求
     */
    private Request buildRequest(HRequest request, HttpClientConfig cfg) {
        String method = HttpRequestUtil.resolveMethod(request);
        String fullUrl = HttpRequestUtil.resolveUrl(request);
        HttpUrl httpUrl;
        try {
            httpUrl = HttpUrl.get(fullUrl);
        } catch (IllegalArgumentException e) {
            throw new HttpException("非法请求地址: " + e.getMessage(), e);
        }
        Map<String, List<String>> headers = HttpHeaderUtil.buildRequestHeaders(
                request, cfg != null ? cfg.getEffectiveDefaultHeaders() : null);
        Request.Builder builder = new Request.Builder().url(httpUrl);
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            for (String value : entry.getValue()) {
                if (value != null) {
                    builder.addHeader(entry.getKey(), value);
                }
            }
        }
        RequestBody requestBody = null;
        if (HttpHeaderUtil.isBodyAllowed(method)) {
            MediaType mediaType = mediaTypeOf(headers);
            byte[] bodyBytes = request.getBodyBytes();
            String body = request.getBody();
            if (bodyBytes != null && bodyBytes.length > 0) {
                requestBody = RequestBody.create(bodyBytes, mediaType);
            } else if (body != null && !body.isBlank()) {
                requestBody = RequestBody.create(body, mediaType);
            }
            if (requestBody == null && requiresRequestBody(method)) {
                requestBody = RequestBody.create(new byte[0], mediaType);
            }
        }
        builder.method(method, requestBody);
        return builder.build();
    }

    /**
     * 从合并后的请求头解析 Content-Type
     *
     * @param headers 合并后的请求头
     * @return MediaType，不存在或非法时返回 null
     */
    private MediaType mediaTypeOf(Map<String, List<String>> headers) {
        List<String> values = headers.get("Content-Type");
        if (values == null || values.isEmpty()) {
            return null;
        }
        return MediaType.parse(values.get(0));
    }

    /**
     * 判断方法是否要求非空请求体（OkHttp 对 POST/PUT/PATCH 强制要求）
     *
     * @param method HTTP 方法
     * @return 是否要求请求体
     */
    private boolean requiresRequestBody(String method) {
        return "POST".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method)
                || "PROPPATCH".equalsIgnoreCase(method)
                || "REPORT".equalsIgnoreCase(method);
    }

    /**
     * 将 OkHttp 响应转换为 {@link HResponse}
     *
     * @param response OkHttp 响应
     * @return HResponse
     */
    private HResponse toResponse(Response response) throws IOException {
        HResponse result = new HResponse();
        result.setVersionSchema(response.protocol() == Protocol.HTTP_2 ? 2 : 11);
        result.setStatusCode(response.code());
        Map<String, List<String>> headerMap = response.headers().toMultimap();
        result.setHeaders(HttpHeaderUtil.toMultiValueHeaders(headerMap));
        result.setHeader(HttpHeaderUtil.toSingleValueHeaders(headerMap));
        ResponseBody body = response.body();
        if (body != null) {
            result.setBody(body.string());
        }
        result.setError(false);
        return result;
    }

    /**
     * 解析协议版本列表
     *
     * @param version 协议版本
     * @return OkHttp 协议列表
     */
    private List<Protocol> protocols(HttpVersion version) {
        if (version == HttpVersion.HTTP_2) {
            return Arrays.asList(Protocol.HTTP_2, Protocol.HTTP_1_1);
        }
        return Collections.singletonList(Protocol.HTTP_1_1);
    }

    /**
     * 获取客户端当前协议版本列表
     *
     * @param okHttpClient OkHttpClient
     * @return 协议列表
     */
    private List<Protocol> protocolsOf(OkHttpClient okHttpClient) {
        return okHttpClient.protocols();
    }

    /**
     * 关闭并释放客户端资源
     *
     * @param target OkHttpClient，可为 null
     */
    private void shutdownQuietly(OkHttpClient target) {
        if (target == null) {
            return;
        }
        try {
            target.dispatcher().executorService().shutdown();
        } catch (Exception ignored) {
            // 忽略关闭异常
        }
        try {
            target.connectionPool().evictAll();
        } catch (Exception ignored) {
            // 忽略关闭异常
        }
    }

    /**
     * 透传信任管理器
     *
     * <p>当使用方仅提供 {@link SSLContext} 而未显式提供 {@link X509TrustManager} 时，
     * 证书校验由 {@link SSLContext} 内部配置的 TrustManager 负责，本实现仅作为
     * OkHttp 的占位适配器，不做额外校验。</p>
     */
    private static final class PassThroughX509TrustManager implements X509TrustManager {

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
            // 由 SSLContext 内部 TrustManager 负责校验
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
            // 由 SSLContext 内部 TrustManager 负责校验
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
