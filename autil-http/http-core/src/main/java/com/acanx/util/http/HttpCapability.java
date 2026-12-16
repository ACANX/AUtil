package com.acanx.util.http;

import com.acanx.annotation.Alpha;

/**
 * HTTP 提供者能力枚举
 *
 * <p>由各 {@link HttpProvider} 实现通过 {@link HttpProvider#supports(HttpCapability)} 声明，
 * 供使用方在引入多个实现或依赖特定能力时做能力探测。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public enum HttpCapability {

    /** HTTP/2 协议 */
    HTTP_2,

    /** 原生异步发送 */
    ASYNC,

    /** 连接池复用 */
    CONNECTION_POOL,

    /** 代理 */
    PROXY,

    /** 自定义 SSL 上下文 */
    CUSTOM_SSL,

    /** 自动重定向 */
    REDIRECT
}
