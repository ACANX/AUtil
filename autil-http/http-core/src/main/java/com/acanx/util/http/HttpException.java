package com.acanx.util.http;

import com.acanx.annotation.Alpha;

/**
 * HTTP 模块异常
 *
 * <p>非受检异常，用于请求参数非法、配置非法、未找到指定提供者等场景。
 * 传输层错误（连接失败、超时等）不走本异常，而是写入 {@link HResponse} 的 error 字段。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public class HttpException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * 构造函数
     *
     * @param message 异常信息
     */
    public HttpException(String message) {
        super(message);
    }

    /**
     * 构造函数
     *
     * @param message 异常信息
     * @param cause   根因异常
     */
    public HttpException(String message, Throwable cause) {
        super(message, cause);
    }
}
