package com.acanx.util.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * HTTP SPI 契约测试抽象基类
 *
 * <p>各实现模块（http-jhc / http-ahc / http-ohc）的子类提供 {@link #provider()}，
 * 继承本基类同一套断言，验证请求/响应模型、错误模型、异步与上下文的跨实现一致性。
 * 测试使用 JDK 内置 {@link HttpServer} 在本地随机端口启动服务，无需外网与第三方依赖。</p>
 *
 * <p>通过 test-jar 机制共享（http-core 打包 test-jar，各模块以 test 作用域依赖）。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
public abstract class AbstractHttpProviderContractTest {

    /** 测试服务器 */
    protected static HttpServer server;

    /** 测试服务地址前缀 */
    protected static String baseUrl;

    private static ExecutorService executor;

    private static ScheduledExecutorService scheduler;

    /**
     * 被测提供者（子类提供具体实现）
     *
     * @return HttpProvider
     */
    protected abstract HttpProvider provider();

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool();
        scheduler = Executors.newSingleThreadScheduledExecutor();
        server.setExecutor(executor);
        server.createContext("/", AbstractHttpProviderContractTest::handle);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
        if (executor != null) {
            executor.shutdownNow();
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    @Test
    void getPlain() {
        HResponse response = provider().send(HRequest.builder().url(baseUrl + "/plain").build());
        assertFalse(response.isError(), response.getErrorMessage());
        assertEquals(200, response.getStatusCode());
        assertEquals("hello", response.getBody());
        assertEquals("one", response.getHeader("X-Single"));
        assertTrue(response.getHeader().containsKey("X-Single"));
        assertNull(response.getHeader("Set-Cookie"), "多值头不应进入单值头");
        assertTrue(response.getVersionSchema() == 2 || response.getVersionSchema() == 11);
    }

    @Test
    void queryParams() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("q", "中文 空格");
        params.put("n", "1");
        HResponse response = provider().send(HRequest.builder()
                .url(baseUrl + "/echo-query")
                .params(params)
                .build());
        assertFalse(response.isError(), response.getErrorMessage());
        String body = response.getBody();
        assertNotNull(body);
        assertTrue(body.contains("q=中文"), body);
        assertTrue(body.contains("空格"), body);
        assertTrue(body.contains("n=1"), body);
    }

    @Test
    void postJsonBody() {
        Map<String, String> header = new HashMap<>();
        header.put("Content-Type", "application/json");
        String body = "{\"name\":\"ac\"}";
        HResponse response = provider().send(HRequest.builder()
                .method("POST")
                .url(baseUrl + "/echo-body")
                .header(header)
                .body(body)
                .build());
        assertFalse(response.isError(), response.getErrorMessage());
        assertEquals(200, response.getStatusCode());
        assertEquals(sha256Hex(body.getBytes(StandardCharsets.UTF_8)), response.getBody());
        assertEquals("POST", response.getHeader("X-Request-Method"));
    }

    @Test
    void postByteBody() {
        byte[] bytes = {0, 1, 2, (byte) 0xFF, (byte) 0x80, 65, 66, 67};
        Map<String, String> header = new HashMap<>();
        header.put("Content-Type", "application/octet-stream");
        HResponse response = provider().send(HRequest.builder()
                .method("POST")
                .url(baseUrl + "/echo-body")
                .header(header)
                .body("should-be-ignored")
                .bodyBytes(bytes)
                .build());
        assertFalse(response.isError(), response.getErrorMessage());
        assertEquals(200, response.getStatusCode());
        assertEquals(sha256Hex(bytes), response.getBody());
        assertEquals(String.valueOf(bytes.length), response.getHeader("X-Received-Body-Length"));
    }

    @Test
    void requestHeaders() {
        Map<String, String> header = new HashMap<>();
        header.put("X-Single", "one");
        Map<String, List<String>> headers = new HashMap<>();
        headers.put("X-Multi", Arrays.asList("v1", "v2"));
        HResponse response = provider().send(HRequest.builder()
                .url(baseUrl + "/echo-headers")
                .header(header)
                .headers(headers)
                .build());
        assertFalse(response.isError(), response.getErrorMessage());
        String body = response.getBody().toLowerCase(Locale.ROOT);
        assertTrue(body.contains("x-single=one"), response.getBody());
        assertTrue(body.contains("x-multi=v1,v2"), response.getBody());
    }

    @Test
    void cookies() {
        Map<String, String> cookies = new LinkedHashMap<>();
        cookies.put("token", "a b");
        cookies.put("uid", "1");
        HResponse response = provider().send(HRequest.builder()
                .url(baseUrl + "/echo-headers")
                .cookies(cookies)
                .build());
        assertFalse(response.isError(), response.getErrorMessage());
        String body = response.getBody().toLowerCase(Locale.ROOT);
        assertTrue(body.contains("cookie="), response.getBody());
        assertTrue(body.contains("uid=1"), response.getBody());
        assertTrue(body.contains("token="), response.getBody());
    }

    @Test
    void multiValueResponseHeaders() {
        HResponse response = provider().send(HRequest.builder().url(baseUrl + "/plain").build());
        assertFalse(response.isError(), response.getErrorMessage());
        List<String> cookies = response.getHeaders().get("Set-Cookie");
        assertNotNull(cookies, "多值响应头应进入 headers");
        assertEquals(2, cookies.size());
        assertTrue(cookies.contains("a=1"));
        assertTrue(cookies.contains("b=2"));
        assertFalse(response.getHeader().containsKey("Set-Cookie"), "多值头不应进入单值头");
        assertFalse(response.getHeaders().containsKey("X-Single"), "单值头不应进入多值头");
    }

    @Test
    void non2xxStatus() {
        HResponse response = provider().send(HRequest.builder().url(baseUrl + "/status/404").build());
        assertFalse(response.isError(), "非2xx状态码不属于传输层错误");
        assertEquals(404, response.getStatusCode());
        assertEquals("status-404", response.getBody());
    }

    @Test
    void connectFailure() {
        int unusedPort = unusedPort();
        HResponse response = provider().send(HRequest.builder()
                .url("http://127.0.0.1:" + unusedPort + "/")
                .connectTimeout(500)
                .readTimeout(500)
                .build());
        assertNotNull(response);
        assertTrue(response.isError());
        assertNotNull(response.getErrorMessage());
        assertEquals(0, response.getStatusCode());
    }

    @Test
    void timeout() {
        HResponse response = provider().send(HRequest.builder()
                .url(baseUrl + "/slow")
                .connectTimeout(2000)
                .readTimeout(200)
                .build());
        assertTrue(response.isError(), "超时应记录为错误");
        assertNotNull(response.getErrorMessage());
        String message = response.getErrorMessage().toLowerCase(Locale.ROOT);
        assertTrue(message.contains("time") || message.contains("超时"), response.getErrorMessage());
    }

    @Test
    void headNoBody() {
        HResponse response = provider().send(HRequest.builder()
                .method("HEAD")
                .url(baseUrl + "/echo-body")
                .body("should-not-send")
                .build());
        assertFalse(response.isError(), response.getErrorMessage());
        assertEquals(200, response.getStatusCode());
        assertEquals("0", response.getHeader("X-Received-Body-Length"));
        assertEquals("HEAD", response.getHeader("X-Request-Method"));
    }

    @Test
    void deleteNoBody() {
        HResponse response = provider().send(HRequest.builder()
                .method("DELETE")
                .url(baseUrl + "/echo-body")
                .body("should-not-send")
                .build());
        assertFalse(response.isError(), response.getErrorMessage());
        assertEquals(200, response.getStatusCode());
        assertEquals("0", response.getHeader("X-Received-Body-Length"));
    }

    @Test
    void closeIdempotent() {
        HResponse response = new HResponse();
        assertFalse(response.isClosed());
        response.close();
        response.close();
        assertTrue(response.isClosed());
    }

    @Test
    void asyncSend() throws Exception {
        HResponse response = provider().sendAsync(HRequest.builder().url(baseUrl + "/plain").build())
                .get(5, TimeUnit.SECONDS);
        assertFalse(response.isError(), response.getErrorMessage());
        assertEquals(200, response.getStatusCode());
        assertEquals("hello", response.getBody());
    }

    @Test
    void contextExecute() {
        HRequest request = HRequest.builder().url(baseUrl + "/plain").build();
        HContext context = new HContext(request);
        provider().execute(context);
        assertNotNull(context.getResponse());
        assertEquals(200, context.getResponse().getStatusCode());
        assertEquals(request.getVersionSchema(), context.getVersionSchema());
    }

    @Test
    void serviceLoaderDiscoversProvider() {
        boolean found = false;
        for (HttpProvider candidate : ServiceLoader.load(HttpProvider.class)) {
            if (candidate.getClass().equals(provider().getClass())) {
                found = true;
                break;
            }
        }
        assertTrue(found, "META-INF/services 应注册 " + provider().getClass().getName());
    }

    @Test
    void httpProviderSelection() {
        String property = HttpProviders.PROVIDER_PROPERTY;
        String previous = System.getProperty(property);
        try {
            System.setProperty(property, provider().getProviderName());
            HttpProviders.reload();
            HttpProvider selected = HttpProviders.get();
            assertEquals(provider().getClass(), selected.getClass());
        } finally {
            if (previous == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, previous);
            }
            HttpProviders.reload();
        }
    }

    @Test
    void facadeSend() {
        HResponse response = HttpUtil.send(HRequest.builder().url(baseUrl + "/plain").build());
        assertFalse(response.isError(), response.getErrorMessage());
        assertEquals(200, response.getStatusCode());
        assertEquals("hello", response.getBody());
        assertNotEquals(null, HttpUtil.provider());
    }

    /**
     * 获取一个当前未被监听的本地端口
     *
     * @return 端口号
     */
    private static int unusedPort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 计算 SHA-256 十六进制字符串
     *
     * @param bytes 原始字节
     * @return 十六进制字符串
     */
    protected static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 测试服务器统一请求处理器
     *
     * @param exchange 请求交换对象
     * @throws IOException IO异常
     */
    private static void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        boolean deferredClose = false;
        try {
            if ("/plain".equals(path)) {
                exchange.getResponseHeaders().add("X-Single", "one");
                exchange.getResponseHeaders().add("Set-Cookie", "a=1");
                exchange.getResponseHeaders().add("Set-Cookie", "b=2");
                send(exchange, 200, "hello");
            } else if ("/echo-body".equals(path)) {
                byte[] body = exchange.getRequestBody().readAllBytes();
                exchange.getResponseHeaders().add("X-Received-Body-Length", String.valueOf(body.length));
                exchange.getResponseHeaders().add("X-Request-Method", exchange.getRequestMethod());
                if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
                    exchange.sendResponseHeaders(200, -1);
                } else {
                    send(exchange, 200, sha256Hex(body));
                }
            } else if ("/echo-headers".equals(path)) {
                StringBuilder sb = new StringBuilder();
                for (Map.Entry<String, List<String>> entry : exchange.getRequestHeaders().entrySet()) {
                    sb.append(entry.getKey()).append("=").append(String.join(",", entry.getValue())).append("\n");
                }
                send(exchange, 200, sb.toString());
            } else if ("/echo-query".equals(path)) {
                String query = exchange.getRequestURI().getQuery();
                send(exchange, 200, query == null ? "" : query);
            } else if (path.startsWith("/status/")) {
                int code = Integer.parseInt(path.substring("/status/".length()));
                send(exchange, code, "status-" + code);
            } else if ("/slow".equals(path)) {
                deferredClose = true;
                scheduler.schedule(() -> delayedSend(exchange, 200, "slow"), 700, TimeUnit.MILLISECONDS);
            } else {
                send(exchange, 404, "not-found");
            }
        } finally {
            if (!deferredClose) {
                exchange.close();
            }
        }
    }

    /**
     * 延迟发送响应（用于超时测试）
     *
     * @param exchange 请求交换对象
     * @param status   状态码
     * @param body     响应体
     */
    private static void delayedSend(HttpExchange exchange, int status, String body) {
        try {
            send(exchange, status, body);
        } catch (IOException ignored) {
            // 客户端可能已超时断开连接
        } finally {
            exchange.close();
        }
    }

    /**
     * 发送响应（文本 UTF-8）
     *
     * @param exchange 请求交换对象
     * @param status   状态码
     * @param body     响应体
     * @throws IOException IO异常
     */
    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
