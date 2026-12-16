package com.acanx.util.http;

import com.acanx.c.HTTPConst;

import java.util.List;
import java.util.Map;

/**
 *  HttpResponse
 */
public class HResponse implements AutoCloseable {
    private int versionSchema;
    private int statusCode;
    private Map<String, String> header;
    private Map<String, List<String>> headers;
    private String body;
    private boolean error;
    private String errorMessage;
    private String stackTrace;
    private boolean closed = false;

    public int getVersionSchema() {
        return versionSchema;
    }

    public void setVersionSchema(int versionSchema) {
        this.versionSchema = versionSchema;
    }

    public Map<String, String> getHeader() {
        return header;
    }

    public void setHeader(Map<String, String> header) {
        this.header = header;
    }

    /**
     * Getters and Setters
     * @return StatusCode
     */
    public int getStatusCode() { return statusCode; }

    /**
     *  statusCode
     * @param statusCode StatusCode
     */
    public void setStatusCode(int statusCode) { this.statusCode = statusCode; }

    /**
     *  Headers
     * @return  Headers
     */
    public Map<String, List<String>> getHeaders() { return headers; }

    /**
     * Headers
     * @param headers Headers
     */
    public void setHeaders(Map<String, List<String>> headers) { this.headers = headers; }

    /**
     *   Body
     * @return Body
     */
    public String getBody() { return body; }

    /**
     *  Body
     * @param body Body
     */
    public void setBody(String body) { this.body = body; }

    /**
     * Error
     * @return Error
     */
    public boolean isError() { return error; }

    /**
     *   Error
     * @param error Error
     */
    public void setError(boolean error) { this.error = error; }

    /**
     * ErrorMessage
     * @return ErrorMessage
     */
    public String getErrorMessage() { return errorMessage; }

    /**
     *   ErrorMessage
     * @param errorMessage ErrorMessage
     */
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    /**
     * StackTrace
     * @return StackTrace
     */
    public String getStackTrace() { return stackTrace; }

    /**
     * StackTrace
     * @param stackTrace StackTrace
     */
    public void setStackTrace(String stackTrace) { this.stackTrace = stackTrace; }

    /**
     * 获取特定响应头的第一个值
     * @param name  key值
     * @return   获取特定响应头的第一个值
     */
    public String getHeader(String name) {
        if (header == null) return null;
        return header.get(name);
    }

    /**
     *  获取所有Cookie
     *
     *  <p>单值响应头存放在 {@link #header}，多值响应头存放在 {@link #headers}，
     *  因此这里两处都取：多值的取 {@code headers}，单值的取 {@code header}。</p>
     * @return   所有Cookie
     */
    public Map<String, String> getCookies() {
        java.util.List<String> cookieHeaders = new java.util.ArrayList<>();
        if (headers != null) {
            java.util.List<String> multi = headers.get(HTTPConst.SET_COOKIE);
            if (multi == null) {
                for (Map.Entry<String, java.util.List<String>> entry : headers.entrySet()) {
                    if (HTTPConst.SET_COOKIE.equalsIgnoreCase(entry.getKey())) {
                        multi = entry.getValue();
                        break;
                    }
                }
            }
            if (multi != null) {
                cookieHeaders.addAll(multi);
            }
        }
        if (header != null) {
            String single = header.get(HTTPConst.SET_COOKIE);
            if (single == null) {
                for (Map.Entry<String, String> entry : header.entrySet()) {
                    if (HTTPConst.SET_COOKIE.equalsIgnoreCase(entry.getKey())) {
                        single = entry.getValue();
                        break;
                    }
                }
            }
            if (single != null) {
                cookieHeaders.add(single);
            }
        }
        if (cookieHeaders.isEmpty()) {
            return null;
        }
        Map<String, String> cookies = new java.util.HashMap<>();
        for (String cookieHeader : cookieHeaders) {
            String[] parts = cookieHeader.split(";")[0].split("=");
            if (parts.length >= 2) {
                cookies.put(parts[0].trim(), parts[1].trim());
            }
        }
        return cookies;
    }

    @Override
    public String toString() {
        return "HttpResponse{" +
                "statusCode=" + statusCode +
                ", headers=" + headers +
                ", content='" + (body != null && body.length() > 100 ?
                body.substring(0, 100) + "..." : body) + '\'' +
                ", error=" + error +
                ", errorMessage='" + errorMessage + '\'' +
                '}';
    }

    /**
     * 标记当前响应对象已关闭
     * @return 是否已关闭
     */
    public boolean isClosed() {
        return closed;
    }

    /**
     * 实现 AutoCloseable 接口，支持 try-with-resources 机制。
     * 本实现幂等且线程安全：可重复调用，首次调用后将 closed 标记置为 true。
     * 底层 HttpClient 由 BaseHTTP 内部管理，本方法无需额外释放逻辑。
     */
    @Override
    public void close() {
        this.closed = true;
    }

}
