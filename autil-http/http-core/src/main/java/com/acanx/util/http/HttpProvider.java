package com.acanx.util.http;

import com.acanx.annotation.Alpha;

import java.util.concurrent.CompletableFuture;

/**
 * HTTP 传输层 SPI：由具体框架（JDK HttpClient、Apache HttpClient、OkHttp 等）实现。
 *
 * <p>实现类必须提供无参构造方法，并在 {@code META-INF/services/com.acanx.util.http.HttpProvider}
 * 中注册；使用方引入对应 Maven 模块后由 {@link HttpProviders} 自动装配。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public interface HttpProvider {

    /**
     * 提供者名称（稳定标识，用于显式选择与日志展示）
     *
     * @return 提供者名称
     */
    String getProviderName();

    /**
     * 是否可用（依赖缺失或类不存在时返回 false）
     *
     * @return 是否可用
     */
    boolean isAvailable();

    /**
     * 优先级，数值越大越优先；默认 0
     *
     * @return 优先级
     */
    default int getPriority() {
        return 0;
    }

    /**
     * 是否声明支持某项能力
     *
     * @param capability 能力
     * @return 是否支持
     */
    default boolean supports(HttpCapability capability) {
        return false;
    }

    /**
     * 应用全局配置（门面设置默认配置或校验配置时调用）
     *
     * @param config 客户端配置，可为 null 表示恢复默认配置
     */
    default void configure(HttpClientConfig config) {
        // 默认空实现，由实现层按需覆盖
    }

    /**
     * 同步发送请求
     *
     * <p>传输层错误（连接失败、超时、读取失败）写入 {@link HResponse} 的 error 字段，
     * 不抛出受检异常；请求参数非法时抛出 {@link HttpException}。</p>
     *
     * @param request 请求对象
     * @return 响应对象
     */
    HResponse send(HRequest request);

    /**
     * 异步发送请求；实现层有原生异步能力时应覆盖
     *
     * @param request 请求对象
     * @return 响应结果的 CompletableFuture
     */
    default CompletableFuture<HResponse> sendAsync(HRequest request) {
        return CompletableFuture.supplyAsync(() -> send(request));
    }

    /**
     * 以上下文方式执行（内部调用 {@link #send(HRequest)} 并回填响应）
     *
     * @param context 请求上下文
     */
    default void execute(HContext context) {
        if (context == null || context.getRequest() == null) {
            throw new HttpException("HContext 或 HRequest 不能为空");
        }
        HRequest request = context.getRequest();
        context.setResponse(send(request));
        context.setVersionSchema(request.getVersionSchema());
    }

    /**
     * 释放资源（连接池、执行器）；默认空实现，调用后 Provider 应仍可再次使用
     */
    default void close() {
        // 默认空实现
    }
}
