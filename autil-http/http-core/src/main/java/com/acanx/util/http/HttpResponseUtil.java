package com.acanx.util.http;

import com.acanx.annotation.Alpha;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/**
 * HTTP 响应错误填充工具
 *
 * <p>统一各传输层实现的传输层错误封装规则：将异常写入
 * {@link HResponse#setError(boolean)}、{@link HResponse#getErrorMessage()} 与
 * {@link HResponse#getStackTrace()}，保证三个实现行为一致。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public final class HttpResponseUtil {

    /**
     * 私有构造：工具类，禁止实例化
     */
    private HttpResponseUtil() {
        // 工具类，禁止实例化
    }

    /**
     * 构造传输层错误响应
     *
     * @param error 异常，可为 null
     * @return      填充了 error / errorMessage / stackTrace 的响应对象
     */
    public static HResponse errorResponse(Throwable error) {
        HResponse response = new HResponse();
        applyError(response, error);
        return response;
    }

    /**
     * 将异常信息填充到已有响应对象
     *
     * @param response 响应对象
     * @param error    异常，可为 null
     */
    public static void applyError(HResponse response, Throwable error) {
        if (response == null) {
            return;
        }
        Throwable cause = unwrap(error);
        response.setError(true);
        if (cause == null) {
            response.setErrorMessage(null);
            response.setStackTrace(null);
            return;
        }
        String message = cause.getMessage();
        response.setErrorMessage(message != null && !message.isBlank()
                ? message : cause.getClass().getName());
        response.setStackTrace(stackTrace(cause));
    }

    /**
     * 获取异常堆栈文本（逐行 {@code toString()} 拼接）
     *
     * @param error 异常
     * @return      堆栈文本；error 为 null 时返回 null
     */
    public static String stackTrace(Throwable error) {
        if (error == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (StackTraceElement element : error.getStackTrace()) {
            sb.append(element.toString()).append("\n");
        }
        return sb.toString();
    }

    /**
     * 解包异步调用中的包装异常（{@link CompletionException} 与 {@link ExecutionException}）
     *
     * @param error 原始异常
     * @return      解包后的异常
     */
    public static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
