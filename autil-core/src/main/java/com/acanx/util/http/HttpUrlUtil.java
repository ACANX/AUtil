package com.acanx.util.http;

import com.acanx.annotation.Alpha;
import com.acanx.c.Const;
import com.acanx.util.URLUtil;

import java.util.Map;
import java.util.StringJoiner;

/**
 * HTTP URL 公共工具
 *
 * <p>统一 URL 查询参数拼接与编码规则，供 {@link BaseHTTP} 与 {@code autil-http}
 * 各传输层实现共用。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public final class HttpUrlUtil {

    /**
     * 私有构造：工具类，禁止实例化
     */
    private HttpUrlUtil() {
        // 工具类，禁止实例化
    }

    /**
     * 构建完整URL（带参数）
     *
     * @param baseUrl   Base资源链接
     * @param params    URL参数
     * @return          完整的URL
     */
    @Alpha
    public static String buildFullUrl(String baseUrl, Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return baseUrl;
        }
        StringJoiner sj = new StringJoiner(Const.STR_AND, baseUrl.contains(Const.STR_QUESTION) ? Const.STR_AND : Const.STR_QUESTION, Const.STR_EMPTY);
        for (Map.Entry<String, String> entry : params.entrySet()) {
            sj.add(URLUtil.encodeParameter(entry));
        }
        return baseUrl + sj.toString();
    }
}
