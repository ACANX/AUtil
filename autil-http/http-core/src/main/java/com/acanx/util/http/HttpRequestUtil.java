package com.acanx.util.http;

import com.acanx.annotation.Alpha;

import java.net.URI;

/**
 * HTTP 请求公共校验与解析工具
 *
 * <p>统一各传输层实现的请求前置校验（请求对象、URL、方法）与 URI 解析，
 * 校验失败抛出 {@link HttpException}。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public final class HttpRequestUtil {

    /**
     * 私有构造：工具类，禁止实例化
     */
    private HttpRequestUtil() {
        // 工具类，禁止实例化
    }

    /**
     * 校验请求对象并解析 HTTP 方法（转大写）
     *
     * @param request 请求对象
     * @return        HTTP 方法
     * @throws HttpException 请求对象或方法非法
     */
    public static String resolveMethod(HRequest request) {
        if (request == null) {
            throw new HttpException("HRequest 不能为空");
        }
        String method = request.getMethod();
        if (method == null || method.isBlank()) {
            throw new HttpException("HTTP 方法不能为空");
        }
        return method.trim().toUpperCase();
    }

    /**
     * 校验请求对象并构建完整 URL（含查询参数）
     *
     * @param request 请求对象
     * @return        完整 URL
     * @throws HttpException 请求对象或 URL 非法
     */
    public static String resolveUrl(HRequest request) {
        if (request == null) {
            throw new HttpException("HRequest 不能为空");
        }
        String url = request.getUrl();
        if (url == null || url.isBlank()) {
            throw new HttpException("请求 URL 不能为空");
        }
        String fullUrl = HttpUrlUtil.buildFullUrl(url, request.getParams());
        if (fullUrl == null || fullUrl.isBlank()) {
            throw new HttpException("请求 URL 不能为空");
        }
        return fullUrl;
    }

    /**
     * 校验请求对象并解析 URI
     *
     * @param request 请求对象
     * @return        URI
     * @throws HttpException 请求对象或 URL 非法
     */
    public static URI resolveUri(HRequest request) {
        String fullUrl = resolveUrl(request);
        try {
            return URI.create(fullUrl);
        } catch (IllegalArgumentException e) {
            throw new HttpException("非法请求地址: " + e.getMessage(), e);
        }
    }
}
