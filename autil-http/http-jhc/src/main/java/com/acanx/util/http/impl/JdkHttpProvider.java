package com.acanx.util.http.impl;

import com.acanx.annotation.Alpha;
import com.acanx.util.http.HContext;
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

import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link HttpProvider} 的 JDK {@link HttpClient} 实现
 *
 * <p>零第三方依赖，作为默认兜底实现（提供者名称 {@code jdk}，优先级 100）。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public class JdkHttpProvider implements HttpProvider {

    private static final String PROVIDER_NAME = "jdk";
    private static final int PRIORITY = 100;
    private static final Object CLIENT_LOCK = new Object();

    private volatile HttpClientConfig config;

    private volatile Map<String, HttpClient> clients = new ConcurrentHashMap<>();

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
            this.clients = new ConcurrentHashMap<>();
        }
    }

    @Override
    public HResponse send(HRequest request) {
        URI uri = HttpRequestUtil.resolveUri(request);
        HttpClientConfig cfg = this.config;
        HttpVersion requestVersion = resolveVersion(request, cfg);
        int connectTimeoutMs = resolveConnectTimeout(request, cfg);
        int readTimeoutMs = resolveReadTimeout(request, cfg);
        HttpClient client = client(requestVersion, connectTimeoutMs, cfg);
        HttpRequest jdkRequest = buildRequest(request, uri, cfg, readTimeoutMs);
        try {
            HttpResponse<String> httpResponse = client.send(jdkRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return toResponse(httpResponse);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return interruptedResponse(e);
        } catch (Exception e) {
            return HttpResponseUtil.errorResponse(e);
        }
    }

    @Override
    public CompletableFuture<HResponse> sendAsync(HRequest request) {
        URI uri = HttpRequestUtil.resolveUri(request);
        HttpClientConfig cfg = this.config;
        HttpVersion requestVersion = resolveVersion(request, cfg);
        int connectTimeoutMs = resolveConnectTimeout(request, cfg);
        int readTimeoutMs = resolveReadTimeout(request, cfg);
        HttpClient client = client(requestVersion, connectTimeoutMs, cfg);
        HttpRequest jdkRequest = buildRequest(request, uri, cfg, readTimeoutMs);
        return client.sendAsync(jdkRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .handle((httpResponse, error) -> {
                    if (error != null) {
                        Throwable cause = HttpResponseUtil.unwrap(error);
                        if (cause instanceof InterruptedException) {
                            return interruptedResponse((InterruptedException) cause);
                        }
                        return HttpResponseUtil.errorResponse(cause);
                    }
                    return toResponse(httpResponse);
                });
    }

    @Override
    public void execute(HContext context) {
        HttpProvider.super.execute(context);
    }

    @Override
    public void close() {
        synchronized (CLIENT_LOCK) {
            this.clients = new ConcurrentHashMap<>();
        }
    }

    /**
     * 获取（或创建）对应版本与连接超时的 HttpClient
     *
     * @param version          协议版本
     * @param connectTimeoutMs 连接超时（毫秒）
     * @param cfg              客户端配置
     * @return HttpClient
     */
    private HttpClient client(HttpVersion version, int connectTimeoutMs, HttpClientConfig cfg) {
        String key = version.name() + "#" + connectTimeoutMs;
        HttpClient client = clients.get(key);
        if (client != null) {
            return client;
        }
        synchronized (CLIENT_LOCK) {
            client = clients.get(key);
            if (client != null) {
                return client;
            }
            HttpClient.Builder builder = HttpClient.newBuilder()
                    .version(HttpVersionMapper.toJdk(version))
                    .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                    .followRedirects(redirectPolicyOf(cfg));
            ProxySelector proxySelector = proxySelectorOf(cfg);
            if (proxySelector != null) {
                builder.proxy(proxySelector);
            }
            if (cfg != null && cfg.getSslContext() != null) {
                builder.sslContext(cfg.getSslContext());
            }
            HttpClient created = builder.build();
            clients.put(key, created);
            return created;
        }
    }

    /**
     * 解析协议版本偏好：单次请求非空时覆盖配置
     *
     * @param request 请求对象
     * @param cfg     客户端配置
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
     * 解析连接超时：单次请求大于 0 时覆盖配置
     *
     * @param request 请求对象
     * @param cfg     客户端配置
     * @return 连接超时（毫秒）
     */
    private int resolveConnectTimeout(HRequest request, HttpClientConfig cfg) {
        if (request != null && request.getConnectTimeout() > 0) {
            return request.getConnectTimeout();
        }
        if (cfg != null && cfg.getConnectTimeoutMs() > 0) {
            return cfg.getConnectTimeoutMs();
        }
        return HttpClientConfig.DEFAULT_CONNECT_TIMEOUT_MS;
    }

    /**
     * 解析读取超时：单次请求大于 0 时覆盖配置
     *
     * @param request 请求对象
     * @param cfg     客户端配置
     * @return 读取超时（毫秒）
     */
    private int resolveReadTimeout(HRequest request, HttpClientConfig cfg) {
        if (request != null && request.getReadTimeout() > 0) {
            return request.getReadTimeout();
        }
        if (cfg != null && cfg.getReadTimeoutMs() > 0) {
            return cfg.getReadTimeoutMs();
        }
        return HttpClientConfig.DEFAULT_READ_TIMEOUT_MS;
    }

    /**
     * 映射重定向策略
     *
     * @param cfg 客户端配置
     * @return JDK 重定向策略
     */
    private HttpClient.Redirect redirectPolicyOf(HttpClientConfig cfg) {
        if (cfg == null || cfg.getRedirectPolicy() == null) {
            return HttpClient.Redirect.NORMAL;
        }
        switch (cfg.getRedirectPolicy()) {
            case NEVER:
                return HttpClient.Redirect.NEVER;
            case NORMAL:
            case ALWAYS:
            default:
                return HttpClient.Redirect.NORMAL;
        }
    }

    /**
     * 构建代理选择器
     *
     * @param cfg 客户端配置
     * @return 代理选择器，未配置代理时返回系统默认
     */
    private ProxySelector proxySelectorOf(HttpClientConfig cfg) {
        if (cfg != null && cfg.getProxyHost() != null && !cfg.getProxyHost().isBlank() && cfg.getProxyPort() > 0) {
            return ProxySelector.of(new InetSocketAddress(cfg.getProxyHost(), cfg.getProxyPort()));
        }
        return ProxySelector.getDefault();
    }

    /**
     * 构建 JDK 请求对象
     *
     * @param request       请求对象
     * @param uri           完整请求 URI
     * @param cfg           客户端配置
     * @param readTimeoutMs 读取超时（毫秒）
     * @return JDK 请求对象
     */
    private HttpRequest buildRequest(HRequest request, URI uri, HttpClientConfig cfg, int readTimeoutMs) {
        String method = HttpRequestUtil.resolveMethod(request);
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofMillis(readTimeoutMs));
        Map<String, List<String>> headers = HttpHeaderUtil.buildRequestHeaders(
                request, cfg != null ? cfg.getEffectiveDefaultHeaders() : null);
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            for (String value : entry.getValue()) {
                if (value != null) {
                    builder.header(entry.getKey(), value);
                }
            }
        }
        boolean bodyAllowed = HttpHeaderUtil.isBodyAllowed(method);
        byte[] bodyBytes = request.getBodyBytes();
        String body = request.getBody();
        if (bodyAllowed && bodyBytes != null && bodyBytes.length > 0) {
            builder.method(method, HttpRequest.BodyPublishers.ofByteArray(bodyBytes));
        } else if (bodyAllowed && body != null && !body.isBlank()) {
            builder.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return builder.build();
    }

    /**
     * 将 JDK 响应转换为 {@link HResponse}
     *
     * @param httpResponse JDK 响应
     * @return HResponse
     */
    private HResponse toResponse(HttpResponse<String> httpResponse) {
        HResponse response = new HResponse();
        response.setVersionSchema(HttpVersionMapper.toSchema(
                HttpVersionMapper.fromJdk(httpResponse.version())));
        response.setStatusCode(httpResponse.statusCode());
        Map<String, List<String>> headers = httpResponse.headers().map();
        response.setHeaders(HttpHeaderUtil.toMultiValueHeaders(headers));
        response.setHeader(HttpHeaderUtil.toSingleValueHeaders(headers));
        response.setBody(httpResponse.body());
        response.setError(false);
        return response;
    }

    /**
     * 构造线程中断错误响应
     *
     * @param e InterruptedException
     * @return 错误响应
     */
    private HResponse interruptedResponse(InterruptedException e) {
        HResponse response = HttpResponseUtil.errorResponse(e);
        response.setErrorMessage("Interrupted: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
        return response;
    }
}
