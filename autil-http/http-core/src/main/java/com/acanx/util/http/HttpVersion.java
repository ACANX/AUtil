package com.acanx.util.http;

import com.acanx.annotation.Alpha;

/**
 * 通用 HTTP 协议版本枚举
 *
 * <p>与具体框架解耦的协议版本表达，供 {@link HttpClientConfig} 使用；
 * 与 JDK 类型的互转见 {@link HttpVersionMapper}。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public enum HttpVersion {

    /** HTTP/1.1 */
    HTTP_1_1,

    /** HTTP/2 */
    HTTP_2
}
