package com.acanx.util.http;

import com.acanx.annotation.Alpha;
import com.acanx.c.HTTPConst;
import com.acanx.c.MimeConst;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * HTTP 工具门面（SPI 版）
 *
 * <p>内部委托 {@link HttpProviders#get()} 选中的 {@link HttpProvider} 完成请求发送，
 * 使用方无需关心具体传输实现；引入对应实现模块（{@code http-jhc}、{@code http-ahc}、
 * {@code http-ohc}）即可声明式完成装配。</p>
 *
 * <p>注意：本类位于 {@code com.acanx.util.http} 包，与 {@code autil-core} 中遗留的
 * {@code com.acanx.util.HttpUtil}（{@code HttpURLConnection} 实现）不同包、不同实现，
 * 新代码请使用本类。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public final class HttpUtil {

    /**
     * 私有构造：工具类，禁止实例化
     */
    private HttpUtil() {
        // 工具类，禁止实例化
    }

    /**
     * 发送请求并返回响应
     *
     * @param request 请求对象
     * @return 响应对象
     */
    public static HResponse send(HRequest request) {
        return HttpProviders.get().send(request);
    }

    /**
     * 异步发送请求
     *
     * @param request 请求对象
     * @return 响应结果的 CompletableFuture
     */
    public static CompletableFuture<HResponse> sendAsync(HRequest request) {
        return HttpProviders.get().sendAsync(request);
    }

    /**
     * 以上下文方式执行
     *
     * @param context 请求上下文
     */
    public static void execute(HContext context) {
        HttpProviders.get().execute(context);
    }

    /**
     * 获取当前选中的提供者
     *
     * @return 提供者
     */
    public static HttpProvider provider() {
        return HttpProviders.get();
    }

    /**
     * 获取全部可用提供者
     *
     * @return 提供者列表
     */
    public static List<HttpProvider> availableProviders() {
        return HttpProviders.availableProviders();
    }

    /**
     * 设置全局默认配置
     *
     * @param config 客户端配置，可为 null 表示恢复默认配置
     */
    public static void setDefaultConfig(HttpClientConfig config) {
        HttpProviders.setDefaultConfig(config);
    }

    /**
     * GET 请求
     *
     * @param url 资源地址
     * @return    响应
     */
    public static HResponse get(String url) {
        return send(HRequest.builder()
                .method(HTTPConst.GET)
                .url(url)
                .build());
    }

    /**
     * GET 请求（带查询参数）
     *
     * @param url    资源地址
     * @param params URL 参数
     * @return       响应
     */
    public static HResponse get(String url, Map<String, String> params) {
        return send(HRequest.builder()
                .method(HTTPConst.GET)
                .url(url)
                .params(params)
                .build());
    }

    /**
     * POST 请求（JSON 请求体）
     *
     * @param url  资源地址
     * @param body 请求体
     * @return     响应
     */
    public static HResponse post(String url, String body) {
        return post(url, null, body);
    }

    /**
     * POST 请求（自定义请求头 + JSON 请求体）
     *
     * @param url    资源地址
     * @param header 请求头
     * @param body   请求体
     * @return       响应
     */
    public static HResponse post(String url, Map<String, String> header, String body) {
        return send(HRequest.builder()
                .method(HTTPConst.POST)
                .url(url)
                .header(jsonHeaders(header))
                .body(body)
                .build());
    }

    /**
     * PUT 请求（JSON 请求体）
     *
     * @param url  资源地址
     * @param body 请求体
     * @return     响应
     */
    public static HResponse put(String url, String body) {
        return send(HRequest.builder()
                .method(HTTPConst.PUT)
                .url(url)
                .header(jsonHeaders(null))
                .body(body)
                .build());
    }

    /**
     * PATCH 请求（JSON 请求体）
     *
     * @param url  资源地址
     * @param body 请求体
     * @return     响应
     */
    public static HResponse patch(String url, String body) {
        return send(HRequest.builder()
                .method(HTTPConst.PATCH)
                .url(url)
                .header(jsonHeaders(null))
                .body(body)
                .build());
    }

    /**
     * DELETE 请求
     *
     * @param url 资源地址
     * @return    响应
     */
    public static HResponse delete(String url) {
        return send(HRequest.builder()
                .method(HTTPConst.DELETE)
                .url(url)
                .build());
    }

    /**
     * 构造带默认 JSON Content-Type 的可变请求头副本
     *
     * @param header 原始请求头，可为 null
     * @return 可变的请求头副本
     */
    private static Map<String, String> jsonHeaders(Map<String, String> header) {
        Map<String, String> headers = new HashMap<>();
        if (header != null) {
            headers.putAll(header);
        }
        boolean hasContentType = headers.keySet().stream()
                .anyMatch(key -> HTTPConst.CONTENT_TYPE.equalsIgnoreCase(key));
        if (!hasContentType) {
            headers.put(HTTPConst.CONTENT_TYPE, MimeConst.JSON);
        }
        return headers;
    }
}
