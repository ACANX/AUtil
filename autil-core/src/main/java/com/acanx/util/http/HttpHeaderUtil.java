package com.acanx.util.http;

import com.acanx.annotation.Alpha;
import com.acanx.c.HTTPConst;
import com.acanx.util.URLUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * HTTP 请求/响应头公共工具
 *
 * <p>统一单值/多值响应头拆分规则与请求头合并规则，供 {@link BaseHTTP} 与
 * {@code autil-http} 各传输层实现（JDK HttpClient、Apache HttpClient、OkHttp）共用，
 * 避免各实现重复编写导致行为分歧。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public final class HttpHeaderUtil {

    /**
     * 私有构造：工具类，禁止实例化
     */
    private HttpHeaderUtil() {
        // 工具类，禁止实例化
    }

    /**
     * 提取单值响应头（仅取值个数为 1 的头部）
     *
     * <p>多值头部（如多个 {@code Set-Cookie}）不进入本结果，只保留在
     * {@link HResponse#getHeaders()} 中；空值的头部两边都不保留。</p>
     *
     * @param headers 原始响应头
     * @return        单值响应头（键名保持响应原文，查找时忽略大小写）
     */
    public static Map<String, String> toSingleValueHeaders(Map<String, List<String>> headers) {
        Map<String, String> singleValueHeaders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (headers == null || headers.isEmpty()) {
            return singleValueHeaders;
        }
        headers.forEach((name, values) -> {
            if (name == null || values == null || values.size() != 1) {
                return;
            }
            singleValueHeaders.put(name, values.get(0));
        });
        return singleValueHeaders;
    }

    /**
     * 提取多值响应头（仅取值个数大于 1 的头部）
     *
     * <p>单值头部不进入本结果，只保留在 {@link HResponse#getHeader()} 中；空值的头部两边都不保留。</p>
     *
     * @param headers 原始响应头
     * @return        多值响应头（键名保持响应原文，查找时忽略大小写）
     */
    public static Map<String, List<String>> toMultiValueHeaders(Map<String, List<String>> headers) {
        Map<String, List<String>> multiValueHeaders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (headers == null || headers.isEmpty()) {
            return multiValueHeaders;
        }
        headers.forEach((name, values) -> {
            if (name == null || values == null || values.size() <= 1) {
                return;
            }
            multiValueHeaders.put(name, values);
        });
        return multiValueHeaders;
    }

    /**
     * 判定指定 HTTP 方法是否允许携带请求体
     *
     * <p>契约：{@code GET}、{@code HEAD}、{@code DELETE} 不携带请求体，其余方法允许携带。
     * 该方法用于 {@code autil-http} 各传输层实现的统一判定。</p>
     *
     * @param method HTTP 方法
     * @return       是否允许携带请求体
     */
    public static boolean isBodyAllowed(String method) {
        if (method == null) {
            return false;
        }
        return !HTTPConst.GET.equalsIgnoreCase(method)
                && !HTTPConst.HEAD.equalsIgnoreCase(method)
                && !HTTPConst.DELETE.equalsIgnoreCase(method);
    }

    /**
     * 构建请求头合并结果
     *
     * <p>合并顺序：默认请求头 → {@link HRequest#getHeader()}（单值，覆盖同名默认头）
     * → {@link HRequest#getHeaders()}（多值，覆盖同名单值头）→ Cookie（由
     * {@link HRequest#getCookies()} 编码拼接，覆盖同名 Cookie 头）。</p>
     *
     * <p>返回结果为大小写不敏感的 {@link TreeMap}，键名保留最后写入时的原文。</p>
     *
     * @param request        请求对象，可为 null
     * @param defaultHeaders 默认请求头，可为 null
     * @return               合并后的请求头（键 → 值列表）
     */
    public static Map<String, List<String>> buildRequestHeaders(HRequest request, Map<String, String> defaultHeaders) {
        Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        addDefaultHeaders(headers, defaultHeaders);
        if (request == null) {
            return headers;
        }
        applySingleValueHeaders(headers, request.getHeader());
        applyMultiValueHeaders(headers, request.getHeaders());
        applyCookies(headers, request.getCookies());
        return headers;
    }

    /**
     * 写入默认请求头
     *
     * @param headers        目标请求头
     * @param defaultHeaders 默认请求头，可为 null
     */
    private static void addDefaultHeaders(Map<String, List<String>> headers, Map<String, String> defaultHeaders) {
        if (defaultHeaders == null || defaultHeaders.isEmpty()) {
            return;
        }
        defaultHeaders.forEach((name, value) -> {
            if (name != null && value != null) {
                headers.computeIfAbsent(name, key -> new ArrayList<>()).add(value);
            }
        });
    }

    /**
     * 写入单值请求头（覆盖同名默认头）
     *
     * @param headers            目标请求头
     * @param singleValueHeaders 单值请求头，可为 null
     */
    private static void applySingleValueHeaders(Map<String, List<String>> headers, Map<String, String> singleValueHeaders) {
        if (singleValueHeaders == null || singleValueHeaders.isEmpty()) {
            return;
        }
        singleValueHeaders.forEach((name, value) -> {
            if (name == null || value == null) {
                return;
            }
            List<String> values = headers.computeIfAbsent(name, key -> new ArrayList<>());
            values.clear();
            values.add(value);
        });
    }

    /**
     * 写入多值请求头（覆盖同名头）
     *
     * @param headers           目标请求头
     * @param multiValueHeaders 多值请求头，可为 null
     */
    private static void applyMultiValueHeaders(Map<String, List<String>> headers, Map<String, List<String>> multiValueHeaders) {
        if (multiValueHeaders == null || multiValueHeaders.isEmpty()) {
            return;
        }
        multiValueHeaders.forEach((name, values) -> {
            if (name == null || values == null) {
                return;
            }
            List<String> target = headers.computeIfAbsent(name, key -> new ArrayList<>());
            target.clear();
            target.addAll(values);
        });
    }

    /**
     * 写入 Cookie 请求头（覆盖同名头）
     *
     * @param headers 目标请求头
     * @param cookies Cookie 键值，可为 null
     */
    private static void applyCookies(Map<String, List<String>> headers, Map<String, String> cookies) {
        if (cookies == null || cookies.isEmpty()) {
            return;
        }
        String cookieHeader = cookies.entrySet().stream()
                .map(URLUtil::encodeParameter)
                .collect(Collectors.joining("; "));
        List<String> target = headers.computeIfAbsent(HTTPConst.COOKIE, key -> new ArrayList<>());
        target.clear();
        target.add(cookieHeader);
    }
}
