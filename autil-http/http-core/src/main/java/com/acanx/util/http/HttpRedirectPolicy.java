package com.acanx.util.http;

import com.acanx.annotation.Alpha;

/**
 * HTTP 重定向策略枚举
 *
 * <p>对应框架的重定向开关语义：{@link #NEVER} 禁止重定向，
 * {@link #NORMAL} 允许常规重定向，{@link #ALWAYS} 允许全部重定向。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public enum HttpRedirectPolicy {

    /** 不跟随重定向 */
    NEVER,

    /** 跟随常规重定向 */
    NORMAL,

    /** 跟随全部重定向 */
    ALWAYS
}
