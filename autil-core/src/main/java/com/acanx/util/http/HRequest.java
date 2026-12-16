package com.acanx.util.http;

import com.acanx.c.HTTPConst;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

/**
 *  HttpRequest
 */
public class HRequest {
    private final int versionSchema = 11;
    // 其他字段保持不变
    private HttpClient.Version httpVersion = HttpClient.Version.HTTP_2;
    private String method = HTTPConst.GET;
    private String url;
    private Map<String, String> params;
    private Map<String, String> header;
    private Map<String, List<String>> headers;
    private Map<String, String> cookies;
    private String body;
    /**
     *  原始字节请求体（二进制保真；与 {@link #body} 互斥，非空时优先）
     *
     *  <p>背景：{@code body(String)} 经 {@code BodyPublishers.ofString}（UTF-8）发送，
     *  非 ASCII 字节不可逆，无法承载任意二进制内容（如文件直传）。本字段由
     *  {@link Builder#bodyBytes(byte[])} 设置，发送时走 {@code BodyPublishers.ofByteArray}。</p>
     */
    private byte[] bodyBytes;
    private int connectTimeout;
    private int readTimeout;
    // Builder 模式
    public static Builder builder() {
        return new Builder();
    }

    // Getters

    public HttpClient.Version getHttpVersion() {return httpVersion;}
    public String getMethod() { return method; }
    public String getUrl() { return url; }
    public Map<String, String> getParams() { return params; }

    public Map<String, String> getHeader() {
        return header;
    }

    public void setHeader(Map<String, String> header) {
        this.header = header;
    }

    /**
     * 获取单值请求头
     *
     * <p>键名忽略大小写（与 {@code HttpURLConnection} 的请求头语义一致）。</p>
     *
     * @param key 头名称
     * @return    头值，不存在时返回 null
     */
    public String getHeader(String key) {
        if (header == null || key == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : header.entrySet()) {
            if (key.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * 获取多值请求头
     *
     * <p>键名忽略大小写；{@link #headers} 尚未设置时返回 null，不抛 NPE。</p>
     *
     * @param key 头名称
     * @return    头值列表，不存在时返回 null
     */
    public List<String> getHeaders(String key) {
        if (headers == null || key == null) {
            return null;
        }
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if (key.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * 设置多值请求头
     *
     * @param headers 多值请求头
     */
    public void setHeaders(Map<String, List<String>> headers) {
        this.headers = headers;
    }

    public int getVersionSchema() {
        return versionSchema;
    }

    public Map<String, List<String>> getHeaders() { return headers; }

    public Map<String, String> getCookies() { return cookies; }
    public String getBody() { return body; }
    public byte[] getBodyBytes() { return bodyBytes; }
    public int getConnectTimeout() { return connectTimeout; }
    public int getReadTimeout() { return readTimeout; }

    /**
     * Builder 类
     */
    public static class Builder {
        private final HRequest config = new HRequest();

        public Builder httpVersion(HttpClient.Version version) {
            config.httpVersion = version;
            return this;
        }

        public Builder method(String method) {
            config.method = method.toUpperCase();
            return this;
        }

        public Builder url(String url) {
            config.url = url;
            return this;
        }

        public Builder params(Map<String, String> params) {
            config.params = params;
            return this;
        }
        public Builder header(Map<String, String> header) {
            config.header = header;
            return this;
        }
        public Builder headers(Map<String, List<String>> headers) {
            config.headers = headers;
            return this;
        }

        public Builder cookies(Map<String, String> cookies) {
            config.cookies = cookies;
            return this;
        }

        public Builder body(String body) {
            config.body = body;
            return this;
        }

        /**
         * 设置原始字节请求体（二进制保真；发送时走 {@code BodyPublishers.ofByteArray}）。
         *
         * <p>与 {@link #body(String)} 互斥：设置后优先使用字节体，String 体被忽略。</p>
         *
         * @param bodyBytes 原始字节（可为 null，表示不设置）
         * @return 本 Builder
         */
        public Builder bodyBytes(byte[] bodyBytes) {
            config.bodyBytes = bodyBytes;
            return this;
        }

        public Builder connectTimeout(int timeout) {
            config.connectTimeout = timeout;
            return this;
        }

        public Builder readTimeout(int timeout) {
            config.readTimeout = timeout;
            return this;
        }

        public Builder authorization(String token) {
            if (config.header == null) {
                config.header = new java.util.HashMap<>();
            }
            config.header.put(HTTPConst.AUTHORIZATION, token);
            return this;
        }

        public Builder contentType(String type) {
            if (config.header == null) {
                config.header = new java.util.HashMap<>();
            }
            config.header.put(HTTPConst.CONTENT_TYPE, type);
            return this;
        }

        public HRequest build() {
            return config;
        }
    }
}
