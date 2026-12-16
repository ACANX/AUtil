package com.acanx.util.http.impl;

import com.acanx.annotation.Alpha;
import com.acanx.util.http.HRequest;
import com.acanx.util.http.HResponse;
import com.acanx.util.http.HttpCapability;
import com.acanx.util.http.HttpClientConfig;
import com.acanx.util.http.HttpException;
import com.acanx.util.http.HttpHeaderUtil;
import com.acanx.util.http.HttpProvider;
import com.acanx.util.http.HttpRedirectPolicy;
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
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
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
        return switch (capability) {
            case HTTP_2, ASYNC, CONNECTION_POOL, PROXY, CUSTOM_SSL, REDIRECT -> true;
            default -> false;
        };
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
        HttpVersion version = resolveVersion(request, cfg);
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
     * 解析协议版本：单次请求非空时覆盖配置，最后回退 HTTP/1.1
     *
     * @param request 请求对象，可为 null
     * @param cfg     客户端配置，可为 null
     * @return 协议版本
     */
    private HttpVersion resolveVersion(HRequest request, HttpClientConfig cfg) {
        if (request != null && request.getHttpVersion() != null) {
            return HttpVersionMapper.fromJdk(request.getHttpVersion());
        }
        if (cfg != null && cfg.getHttpVersion() != null) {
            return cfg.getHttpVersion();
        }
        return HttpVersion.HTTP_1_1;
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
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(resolveConnectTimeout(cfg), TimeUnit.MILLISECONDS)
                .readTimeout(resolveReadTimeout(cfg), TimeUnit.MILLISECONDS)
                .protocols(protocols(resolveVersion(null, cfg)));
        applyRedirectPolicy(builder, cfg);
        applyProxy(builder, cfg);
        applyConnectionPool(builder, cfg);
        if (cfg != null) {
            applySsl(builder, cfg);
            builder.retryOnConnectionFailure(cfg.isRetryOnConnectionFailure());
        }
        return builder.build();
    }

    /**
     * 解析连接超时（配置值优先，最后内置默认）
     *
     * @param cfg 客户端配置，可为 null
     * @return 连接超时（毫秒）
     */
    private int resolveConnectTimeout(HttpClientConfig cfg) {
        if (cfg != null && cfg.getConnectTimeoutMs() > 0) {
            return cfg.getConnectTimeoutMs();
        }
        return HttpClientConfig.DEFAULT_CONNECT_TIMEOUT_MS;
    }

    /**
     * 解析读取超时（配置值优先，最后内置默认）
     *
     * @param cfg 客户端配置，可为 null
     * @return 读取超时（毫秒）
     */
    private int resolveReadTimeout(HttpClientConfig cfg) {
        if (cfg != null && cfg.getReadTimeoutMs() > 0) {
            return cfg.getReadTimeoutMs();
        }
        return HttpClientConfig.DEFAULT_READ_TIMEOUT_MS;
    }

    /**
     * 应用重定向策略
     *
     * @param builder OkHttpClient Builder
     * @param cfg     客户端配置，可为 null
     */
    private void applyRedirectPolicy(OkHttpClient.Builder builder, HttpClientConfig cfg) {
        boolean redirects = cfg == null || cfg.getRedirectPolicy() != HttpRedirectPolicy.NEVER;
        builder.followRedirects(redirects).followSslRedirects(redirects);
    }

    /**
     * 应用代理配置
     *
     * @param builder OkHttpClient Builder
     * @param cfg     客户端配置，可为 null
     */
    private void applyProxy(OkHttpClient.Builder builder, HttpClientConfig cfg) {
        if (cfg == null) {
            return;
        }
        if (cfg.getProxyHost() != null && !cfg.getProxyHost().isBlank() && cfg.getProxyPort() > 0) {
            builder.proxy(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(cfg.getProxyHost(), cfg.getProxyPort())));
        }
    }

    /**
     * 应用连接池配置
     *
     * @param builder OkHttpClient Builder
     * @param cfg     客户端配置，可为 null
     */
    private void applyConnectionPool(OkHttpClient.Builder builder, HttpClientConfig cfg) {
        if (cfg == null || (cfg.getMaxConnections() <= 0 && cfg.getKeepAliveMinutes() <= 0)) {
            return;
        }
        int maxIdle = cfg.getMaxConnections() > 0 ? cfg.getMaxConnections() : 5;
        int keepAlive = cfg.getKeepAliveMinutes() > 0 ? cfg.getKeepAliveMinutes() : 5;
        builder.connectionPool(new ConnectionPool(maxIdle, keepAlive, TimeUnit.MINUTES));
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
                trustManager = defaultTrustManager();
            }
            builder.sslSocketFactory(sslContext.getSocketFactory(), trustManager);
        }
        if (cfg.getHostnameVerifier() != null) {
            builder.hostnameVerifier(cfg.getHostnameVerifier());
        }
    }

    /**
     * 获取 JVM 默认信任管理器（用于 OKHttp 配套校验，实际握手仍由自定义 SSLContext 完成）
     *
     * @return 默认 X509TrustManager
     */
    private X509TrustManager defaultTrustManager() {
        try {
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init((KeyStore) null);
            for (TrustManager manager : factory.getTrustManagers()) {
                if (manager instanceof X509TrustManager x509) {
                    return x509;
                }
            }
        } catch (GeneralSecurityException e) {
            throw new HttpException("初始化默认 TrustManager 失败: " + e.getMessage(), e);
        }
        throw new HttpException("未找到可用的 X509TrustManager");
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
        HttpUrl httpUrl = parseUrl(HttpRequestUtil.resolveUrl(request));
        Map<String, List<String>> headers = HttpHeaderUtil.buildRequestHeaders(
                request, cfg != null ? cfg.getEffectiveDefaultHeaders() : null);
        Request.Builder builder = new Request.Builder().url(httpUrl);
        applyHeaders(builder, headers);
        RequestBody requestBody = resolveRequestBody(request, method, headers);
        builder.method(method, requestBody);
        return builder.build();
    }

    /**
     * 解析完整 URL
     *
     * @param fullUrl 完整 URL
     * @return OkHttp HttpUrl
     */
    private HttpUrl parseUrl(String fullUrl) {
        try {
            return HttpUrl.get(fullUrl);
        } catch (IllegalArgumentException e) {
            throw new HttpException("非法请求地址: " + e.getMessage(), e);
        }
    }

    /**
     * 写入请求头
     *
     * @param builder Request.Builder
     * @param headers 合并后的请求头
     */
    private void applyHeaders(Request.Builder builder, Map<String, List<String>> headers) {
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            for (String value : entry.getValue()) {
                if (value != null) {
                    builder.addHeader(entry.getKey(), value);
                }
            }
        }
    }

    /**
     * 构造请求体（字节体优先于字符串体，不携带体的方法返回 null）
     *
     * @param request 请求对象
     * @param method  HTTP 方法
     * @param headers 合并后的请求头
     * @return RequestBody，可为 null
     */
    private RequestBody resolveRequestBody(HRequest request, String method, Map<String, List<String>> headers) {
        if (!HttpHeaderUtil.isBodyAllowed(method)) {
            return null;
        }
        MediaType mediaType = mediaTypeOf(headers);
        byte[] bodyBytes = request.getBodyBytes();
        String body = request.getBody();
        RequestBody requestBody = null;
        if (bodyBytes != null && bodyBytes.length > 0) {
            requestBody = RequestBody.create(bodyBytes, mediaType);
        } else if (body != null && !body.isBlank()) {
            requestBody = RequestBody.create(body, mediaType);
        }
        if (requestBody == null && requiresRequestBody(method)) {
            requestBody = RequestBody.create(new byte[0], mediaType);
        }
        return requestBody;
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
}
