package com.acanx.util.http;

import com.acanx.annotation.Alpha;

import java.net.http.HttpClient;

/**
 * HTTP 协议版本映射工具
 *
 * <p>负责通用 {@link HttpVersion}、{@link HRequest} 中的 JDK 版本类型
 * （{@link HttpClient.Version}）与 {@code versionSchema} 数值之间的互转。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public final class HttpVersionMapper {

    /**
     * 私有构造：工具类，禁止实例化
     */
    private HttpVersionMapper() {
        // 工具类，禁止实例化
    }

    /**
     * 将 JDK 协议版本映射为通用 {@link HttpVersion}
     *
     * @param version JDK 协议版本，可为 null
     * @return        通用协议版本（null 时返回 {@link HttpVersion#HTTP_1_1}）
     */
    public static HttpVersion fromJdk(HttpClient.Version version) {
        return HttpClient.Version.HTTP_2 == version ? HttpVersion.HTTP_2 : HttpVersion.HTTP_1_1;
    }

    /**
     * 将通用 {@link HttpVersion} 映射为 JDK 协议版本
     *
     * @param version 通用协议版本，可为 null
     * @return        JDK 协议版本（null 时返回 {@link HttpClient.Version#HTTP_1_1}）
     */
    public static HttpClient.Version toJdk(HttpVersion version) {
        return HttpVersion.HTTP_2 == version ? HttpClient.Version.HTTP_2 : HttpClient.Version.HTTP_1_1;
    }

    /**
     * 将通用协议版本映射为 {@code versionSchema} 数值
     *
     * @param version 通用协议版本
     * @return        HTTP/2 返回 2，其余返回 11
     */
    public static int toSchema(HttpVersion version) {
        return HttpVersion.HTTP_2 == version ? 2 : 11;
    }

    /**
     * 将 {@code versionSchema} 数值映射为通用协议版本
     *
     * @param schema versionSchema 数值
     * @return       2 返回 {@link HttpVersion#HTTP_2}，其余返回 {@link HttpVersion#HTTP_1_1}
     */
    public static HttpVersion fromSchema(int schema) {
        return schema == 2 ? HttpVersion.HTTP_2 : HttpVersion.HTTP_1_1;
    }
}
