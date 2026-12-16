# autil-http 模块群与 HTTP SPI 传输层设计提案

> 状态：待评审
> 作者：ACANX
> 日期：2026-12-16
> 适用范围：`autil-http` 模块群（`http-core` SPI 契约层、`http-jhc` / `http-ahc` / `http-ohc` 三实现）
> 关联提案：
> - `Docs/DevProposal/HttpApiJsonProposal.md` — `JSONSerialization` 传输层 JSON 约定（HTTP 请求/响应体 JSON 转换复用该契约）
> - `Docs/DevProposal/BaseHTTPByteBodyIssueProposal.md` — `HRequest.bodyBytes` 原始字节请求体来源

---

## 1. 需求清单

> 本提案的所有需求在此分条列出，作为提案的目标与验收依据。**后续新增的需求在此节增量补充**（新增条目编号顺延），保持清单始终是最新完整的需求全集。
> 编号规则：`M` = 模型/方法（Model/Method）需求，`S` = SPI 需求，`C` = 配置（Config）需求，`I` = 实现（Implementation）需求，`E` = 扩展性（Extension）需求。

### 1.1 模型与方法需求（M）

- **[M-01] 复用既有 `HRequest` / `HResponse` / `HContext`**：不复制模型，直接复用 `autil-core` 中的 `com.acanx.util.http.HRequest`、`com.acanx.util.http.HResponse`、`com.acanx.util.http.HContext` 作为统一请求/响应模型（→ §5）。
- **[M-02] 保持模型向后兼容**：不得删除、重命名或改签名 `HRequest` / `HResponse` / `HContext` 的现有公开成员；新增能力只做增量扩展（→ §5.4、§11）。
- **[M-03] 提供统一门面**：`http-core` 提供静态门面，覆盖 `send(HRequest)` 与常用快捷方法（GET / POST / PUT / PATCH / DELETE 等），内部委托 SPI 实现（→ §6.5）。
- **[M-04] 请求体语义统一**：`bodyBytes` 优先于 `body`，两者皆空则无体；不同实现层对请求体优先级、允许带体方法的判定保持一致（→ §5.3、§7.4）。
- **[M-05] 响应模型填充规范统一**：状态码、头（单值/多值拆分）、响应体、错误标记、协议版本等字段在三个实现层语义一致（→ §5.2、§8）。

### 1.2 SPI 需求（S）

- **[S-01] 定义传输层 SPI 接口 `HttpProvider`**：输出统一的同步发送、异步发送、上下文执行、可用性探测、生命周期管理方法（→ §6.1）。
- **[S-02] 提供者能力声明**：提供者名称、可用性、优先级、能力集合（`HttpCapability`）由实现自报，避免在 `http-core` 集中硬编码类名优先级表（→ §6.1、§6.3）。
- **[S-03] `ServiceLoader` 自动装配**：`http-core` 通过 `META-INF/services/com.acanx.util.http.HttpProvider` 加载实现，引入实现模块的 Maven 依赖即完成装配，无需任何代码配置（→ §6.4、§9）。
- **[S-04] 多实现共存时的确定性解析**：存在多个可用实现时按「显式指定 > 优先级 > 类名」的确定性顺序选择，可复现、可覆盖（→ §6.4）。
- **[S-05] 无实现时的明确失败**：未引入任何实现模块时，调用门面抛出信息清晰的异常（指明应引入的 artifact），不在静默中降级（→ §6.4）。
- **[S-06] SPI 接口不绑定具体框架 API**：`http-core` 的契约、配置、异常类型不得引用 Apache HttpClient、OkHttp 等任何第三方类型（→ §3、§6）。

### 1.3 配置需求（C）

- **[C-01] 定义通用客户端配置 `HttpClientConfig`**：承载连接超时、读取超时、重定向、代理、SSL、连接池、默认请求头、HTTP 版本偏好等跨框架通用项（→ §7）。
- **[C-02] 配置优先级明确**：单次请求字段（`HRequest`）覆盖全局配置（`HttpClientConfig`），全局配置覆盖实现内置默认值（→ §7.3）。
- **[C-03] 不支持项可降级并可见**：实现不支持某配置项时保持默认行为，并通过能力集合 `HttpCapability` 声明，不抛隐晦异常（→ §7.4）。
- **[C-04] 无配置开箱可用**：不传 `HttpClientConfig` 时按默认超时与默认行为执行（→ §7.2）。

### 1.4 实现需求（I）

- **[I-01] `http-jhc` 实现**：基于 JDK 内置 `java.net.http.HttpClient`，零第三方依赖，作为兜底实现（→ §10.1）。
- **[I-02] `http-ahc` 实现**：基于 Apache HttpClient 5.x（`httpclient5`）（→ §10.2）。
- **[I-03] `http-ohc` 实现**：基于 OkHttp（4.x 稳定线）（→ §10.3）。
- **[I-04] 共享契约测试**：`http-core` 提供抽象契约测试基类（test-jar），三个实现模块继承同一套断言，用本地 `HttpServer` 离线验证（→ §12）。
- **[I-05] 模块结构与 `autil-json` 对齐**：聚合模块 `autil-http` + 子模块 `http-core` / `http-jhc` / `http-ahc` / `http-ohc`（→ §4）。

### 1.5 扩展性需求（E）

- **[E-01] 新传输框架可插拔**：后续新增实现模块（如 Jetty Client、Vert.x、异步 HTTP/2 客户端）只需实现 `HttpProvider` 并注册 SPI，不改 `http-core` 契约（→ §6、§14）。
- **[E-02] 与既有 `BaseHTTP` 平滑衔接**：现有 `com.acanx.util.http.BaseHTTP` 行为不变；后续可把 `BaseHTTP.execute` 委托到默认 SPI 实现（→ §11）。
- **[E-03] 与 JSON 契约衔接**：请求/响应体序列化复用 `autil-json` 的 `JSONSerialization`（下划线 / 小驼峰），HTTP 层不重复定义 JSON 规则（→ §13）。
- **[E-04] 二阶段扩展预留**：流式请求/响应、二进制响应体（`HResponse.bodyBytes`）、拦截器链、multipart、连接复用观测等作为后续增量（→ §14）。

---

## 2. 背景与目标

### 2.1 背景

`autil-core` 已有 HTTP 相关能力：

- 模型：`HRequest` / `HResponse` / `HContext`（`com.acanx.util.http` 包），提供 builder、单值/多值头、cookie、超时、HTTP 版本、`bodyBytes` 等字段；
- 传输实现：`BaseHTTP`（基于 JDK 8+ `HttpURLConnection` 与 JDK `HttpClient` 两种历史形态，现为 JDK `HttpClient`）；
- 常量：`HTTPConst` / `HTTPC` 承载方法与请求头常量；
- 老工具：`com.acanx.util.HttpUtil`（基于 `HttpURLConnection`，JDK 8 时代遗留）。

现状问题：

1. **传输层不可替换**：调用方只能使用 JDK `HttpClient`，无法切换到 Apache HttpClient 或 OkHttp，连接池策略、代理、SSL、HTTP/2 支持等能力完全受限于单一实现。
2. **`autil-json` 已有成熟的 SPI 范式，HTTP 层尚未对齐**：`JSONUtil` 通过 `ServiceLoader` 自动选择 `JSONProvider`，引入实现模块即生效；HTTP 层缺少同等范式。
3. **请求/响应模型与传输实现耦合**：`HRequest` 中的 `java.net.http.HttpClient.Version` 字段直接引用 JDK API，需在契约层做映射收敛说明。
4. **公共逻辑重复**：URL 参数拼接、单值/多值响应头拆分、cookie 编码等逻辑若每个实现各写一份，容易产生行为分歧。

### 2.2 目标

建立与 `autil-json` 对称的 `autil-http` 模块群：

- **模型统一**：继续用 `HRequest` / `HResponse` / `HContext` 表达请求与响应；
- **契约统一**：`http-core` 定义与框架无关的 `HttpProvider` SPI 与 `HttpClientConfig` 配置；
- **实现可插拔**：`http-jhc`、`http-ahc`、`http-ohc` 各自实现 SPI；
- **声明式装配**：使用方只需在 `pom.xml` 引入一个实现模块，SPI 自动注入，无需代码选用。

一句话概括：**「模型复用 `autil-core`，契约落在 `http-core`，传输实现按 Maven 依赖声明式注入」**。

---

## 3. 设计原则

1. **模型复用不重造**——`HRequest` / `HResponse` / `HContext` 保留在 `autil-core`，`http-core` 直接依赖并复用。
2. **契约与实现分离**——`http-core` 只定义接口、配置、异常、工具与门面，不包含任何具体传输框架依赖。
3. **声明式装配**——Maven 依赖即装配，`ServiceLoader` 完成注入，与 `autil-json` 的 `JSONProvider` 机制一致。
4. **行为一致优先**——同一 `HRequest` 在三个实现下返回结构一致的 `HResponse`；框架差异在支持度矩阵中显式声明。
5. **兼容先行**——既有 `BaseHTTP` / `HttpUtil` / `HRequest` / `HResponse` 不破坏，新增模块为纯增量。
6. **可测试且离线可验证**——契约测试不依赖外网，使用本地 `HttpServer` 驱动。

---

## 4. 总体架构与模块划分

### 4.1 模块清单

| 模块 | 类型 | 职责 | 内部依赖 |
| --- | --- | --- | --- |
| `autil-http` | pom | 聚合 POM，统一管理版本与插件 | 无 |
| `http-core` | jar | SPI 契约、配置、异常、工具、门面、契约测试基类（test-jar） | `autil-core` |
| `http-jhc` | jar | JDK `HttpClient` 的 `HttpProvider` 实现 | `autil-core` |
| `http-ahc` | jar | Apache HttpClient 5 的 `HttpProvider` 实现 | `autil-core` |
| `http-ohc` | jar | OkHttp 的 `HttpProvider` 实现 | `autil-core` |

> 与 `autil-json` 的对称关系：`json-core` 对应 `http-core`；`json-jackson` / `json-gson` / `json-fastjson` 对应 `http-jhc` / `http-ahc` / `http-ohc`。

### 4.2 依赖关系

```
autil-http (聚合 POM)
├─ http-core ──────────────→ autil-core（复用 HRequest / HResponse / HContext / HTTPConst）
├─ http-jhc ───────────────→ autil-core、http-core（+ JDK 内置 java.net.http，无第三方依赖）
├─ http-ahc ────────────→ autil-core、http-core、org.apache.httpcomponents.client5:httpclient5
└─ http-ohc ────────────→ autil-core、http-core、com.squareup.okhttp3:okhttp（传递 kotlin-stdlib）
```

依赖方向严格单向：`autil-core` → `http-core` → 各实现模块；`autil-core` 不反向依赖 `autil-http` 模块群。

### 4.3 包名规划

| 包名 | 模块 | 承载内容 |
| --- | --- | --- |
| `com.acanx.util.http` | `autil-core` | 既有模型 `HRequest`、`HResponse`、`HContext` 与公共工具 `HttpHeaderUtil`、`HttpUrlUtil` |
| `com.acanx.util.http` | `http-core` | SPI 契约 `HttpProvider`、`HttpCapability`、`HttpVersion`、`HttpRedirectPolicy`、`HttpClientConfig`、`HttpException`、`HttpProviders`、`HttpUtil`、`HttpVersionMapper`、`HttpRequestUtil`、`HttpResponseUtil` |
| `com.acanx.util.http.impl` | 实现模块 | 实现类 `JdkHttpProvider`、`ApacheHttpProvider`、`OkHttpProvider` |

> **拆分包（split package）说明**：`autil-core` 与 `http-core` 同含 `com.acanx.util.http` 包。当前项目为 classpath 模式，不启用 JPMS 模块描述符，classpath 下同包合并无影响；若未来引入 `module-info.java`，需要把模型与契约合并到同一模块或统一迁移到 `com.acanx.util.http.core` 子包。本提案选择同包，保持 `import com.acanx.util.http.*` 的使用一致性，并在风险登记中记录（→ §15）。

### 4.4 SPI 注册文件

| 模块 | 资源文件 | 内容 |
| --- | --- | --- |
| `http-jhc` | `META-INF/services/com.acanx.util.http.HttpProvider` | `com.acanx.util.http.impl.JdkHttpProvider` |
| `http-ahc` | `META-INF/services/com.acanx.util.http.HttpProvider` | `com.acanx.util.http.impl.ApacheHttpProvider` |
| `http-ohc` | `META-INF/services/com.acanx.util.http.HttpProvider` | `com.acanx.util.http.impl.OkHttpProvider` |

---

## 5. 通用请求/响应模型（复用 `autil-core`）

### 5.1 模型字段摘要

| 类型 | 字段 | 含义 |
| --- | --- | --- |
| `HRequest` | `versionSchema` | 请求侧协议版本标记（默认 11） |
| `HRequest` | `httpVersion` | 期望的 HTTP 协议版本（当前类型为 `java.net.http.HttpClient.Version`） |
| `HRequest` | `method` | HTTP 方法，默认 `GET` |
| `HRequest` | `url` | 资源地址 |
| `HRequest` | `params` | URL 查询参数，发送前编码并拼接 |
| `HRequest` | `header` | 单值请求头 |
| `HRequest` | `headers` | 多值请求头 |
| `HRequest` | `cookies` | Cookie 键值，发送前拼接为 `Cookie` 头 |
| `HRequest` | `body` | 字符串请求体 |
| `HRequest` | `bodyBytes` | 原始字节请求体（二进制保真，与 `body` 互斥且优先） |
| `HRequest` | `connectTimeout` | 连接超时（毫秒，0 表示使用默认值） |
| `HRequest` | `readTimeout` | 读取超时（毫秒，0 表示使用默认值） |
| `HResponse` | `versionSchema` | 响应协商到的协议版本（2 或 11） |
| `HResponse` | `statusCode` | HTTP 状态码 |
| `HResponse` | `header` | 单值响应头（值个数为 1 的头） |
| `HResponse` | `headers` | 多值响应头（值个数大于 1 的头） |
| `HResponse` | `body` | 响应体字符串 |
| `HResponse` | `error` | 是否发生传输层错误 |
| `HResponse` | `errorMessage` | 错误信息 |
| `HResponse` | `stackTrace` | 错误堆栈 |
| `HResponse` | `closed` | 是否已关闭（`close()` 幂等） |

### 5.2 响应头拆分与 `versionSchema` 契约

- 响应头统一由 `autil-core` 的 `HttpHeaderUtil` 拆分（`http-core` 直接复用）：值个数为 1 的头进入 `HResponse.header`，值个数大于 1 的头进入 `HResponse.headers`，两边互补不重复（与 `BaseHTTP` 现有 `toSingleValueHeaders` / `toMultiValueHeaders` 行为一致）。
- 拆分结果使用大小写不敏感的 `TreeMap` 存储，键名保持框架返回的原文。
- `versionSchema` 统一约定：协商到 HTTP/2 记 `2`，其余（HTTP/1.1 及以下）记 `11`，与 `BaseHTTP.toVersionSchema` 一致。
- 实现层不得自行发明响应头拆分逻辑，必须调用 `HttpHeaderUtil`，保证三个实现结果一致。

### 5.3 请求体与方法判定契约

| 规则 | 约定 |
| --- | --- |
| 请求体优先级 | `bodyBytes` 非空（长度大于 0）时使用字节体，忽略 `body`；否则 `body` 非空白时使用字符串体；两者皆不满足则无体 |
| 字节体编码 | 直接以原始字节发送，不做任何字符集转换（二进制保真） |
| 字符串体编码 | 按 UTF-8 编码发送 |
| `GET` 方法 | 不发送请求体 |
| `HEAD` 方法 | 不发送请求体 |
| `DELETE` 方法 | 不发送请求体 |
| 其他方法 | 按上述优先级发送请求体 |

> 与现有 `BaseHTTP` 的差异：`BaseHTTP` 当前仅对 `GET` 与 `DELETE` 禁用请求体，`HEAD` 会带体；本提案统一为 `GET`、`HEAD`、`DELETE` 均不带体。`http-core` 的契约测试按本表断言；`BaseHTTP` 保持现有行为不动（→ §11）。

### 5.4 `httpVersion` 的耦合处理

`HRequest.httpVersion` 现类型为 `java.net.http.HttpClient.Version`，属于 JDK API 类型。处理方案：

- **本提案（短期）**：不改 `HRequest` 字段类型以保持二进制与源码兼容；`http-core` 新增通用枚举 `HttpVersion`（`HTTP_1_1`、`HTTP_2`）及转换工具，实现层从 `HRequest.getHttpVersion()` 映射到各自框架的协议版本。调用方仍可使用 `HRequest.builder().httpVersion(HttpClient.Version.HTTP_2)` 或默认值。
- **长期（V2 大版本）**：若模型版本化，再把字段类型收敛为 `HttpVersion` 并保留兼容桥接方法（不在本提案范围）。

### 5.5 新增公共工具（上移/共享）

| 工具类 | 方法 | 来源/说明 |
| --- | --- | --- |
| `HttpHeaderUtil` | `toSingleValueHeaders(Map<String, List<String>>)` | 位于 `autil-core`；从 `BaseHTTP` 私有方法上移，供全部实现共用 |
| `HttpHeaderUtil` | `toMultiValueHeaders(Map<String, List<String>>)` | 位于 `autil-core`；从 `BaseHTTP` 私有方法上移，供全部实现共用 |
| `HttpHeaderUtil` | `isBodyAllowed(String)` | 位于 `autil-core`；契约统一的方法带体判定（GET / HEAD / DELETE 不带体） |
| `HttpHeaderUtil` | `buildRequestHeaders(HRequest, Map<String, String>)` | 位于 `autil-core`；默认头、单值头、多值头、Cookie 的合并规则 |
| `HttpUrlUtil` | `buildFullUrl(String, Map<String, String>)` | 位于 `autil-core`；`BaseHTTP.buildFullUrl` 委托本方法，参数编码与拼接规则一致 |
| `HttpVersionMapper` | `fromJdk(HttpClient.Version)` | 位于 `http-core`；将 `HRequest` 中的 JDK 版本类型映射为通用 `HttpVersion` |
| `HttpVersionMapper` | `toSchema(HttpVersion)` | 位于 `http-core`；将通用版本枚举映射为 `versionSchema` 数值 |
| `HttpVersionMapper` | `fromSchema(int)` | 位于 `http-core`；将 `versionSchema` 数值映射为通用 `HttpVersion` |
| `HttpRequestUtil` | `resolveMethod(HRequest)` | 位于 `http-core`；请求方法校验与大写化 |
| `HttpRequestUtil` | `resolveUrl(HRequest)` | 位于 `http-core`；请求 URL 校验与查询参数拼接 |
| `HttpRequestUtil` | `resolveUri(HRequest)` | 位于 `http-core`；请求 URI 解析（非法地址抛 `HttpException`） |
| `HttpResponseUtil` | `errorResponse(Throwable)` | 位于 `http-core`；统一构造传输层错误响应 |
| `HttpResponseUtil` | `applyError(HResponse, Throwable)` | 位于 `http-core`；将异常填充到已有响应对象 |

> `HttpHeaderUtil` 与 `HttpUrlUtil` 放在 `autil-core` 的 `com.acanx.util.http` 包，使 `BaseHTTP` 可内部委托公共工具（依赖方向 `autil-core` → `http-core` 不可逆），避免两份实现；`BaseHTTP` 的公开静态方法签名保持不变。

---

## 6. SPI 契约设计

### 6.1 `HttpProvider` 接口

```java
package com.acanx.util.http;

import com.acanx.annotation.Alpha;

import java.util.concurrent.CompletableFuture;

/**
 * HTTP 传输层 SPI：由具体框架（JDK HttpClient、Apache HttpClient、OkHttp 等）实现。
 *
 * <p>实现类必须提供无参构造方法，并在 {@code META-INF/services/com.acanx.util.http.HttpProvider}
 * 中注册；使用方引入对应 Maven 模块后由 {@link HttpProviders} 自动装配。</p>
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
        context.setResponse(send(context.getRequest()));
    }

    /**
     * 释放资源（连接池、执行器）；默认空实现，调用后 Provider 应仍可再次使用
     */
    default void close() {
        // 默认空实现
    }
}
```

### 6.2 方法说明

| 方法 | 必需/默认 | 说明 |
| --- | --- | --- |
| `getProviderName()` | 必需 | 稳定标识，如 `jdk`、`apache`、`okhttp` |
| `isAvailable()` | 必需 | 探测实现依赖是否可用；不可用的提供者不参与选择 |
| `getPriority()` | 默认 | 默认返回 0；实现模块返回自身优先级建议值 |
| `supports(HttpCapability)` | 默认 | 能力探测；未覆盖时返回 false |
| `configure(HttpClientConfig)` | 默认 | 应用全局配置；默认空实现 |
| `send(HRequest)` | 必需 | 同步发送，返回 `HResponse` |
| `sendAsync(HRequest)` | 默认 | 默认包装 `send` 到公共 ForkJoinPool；实现应覆盖为原生异步 |
| `execute(HContext)` | 默认 | 调用 `send` 并回填 `context.setResponse` |
| `close()` | 默认 | 释放资源；默认空实现 |

### 6.3 能力与版本类型

`HttpCapability` 枚举（一行一个常量）：

```java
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
```

`HttpVersion` 枚举（一行一个常量）：

```java
public enum HttpVersion {
    /** HTTP/1.1 */
    HTTP_1_1,
    /** HTTP/2 */
    HTTP_2
}
```

`HttpException` 为非受检异常（继承 `RuntimeException`），用于请求参数非法、未找到可用提供者、配置非法等场景。

### 6.4 SPI 装载与选择

`HttpProviders` 类（位于 `http-core`）负责加载与解析：

1. **加载**：`ServiceLoader.load(HttpProvider.class)`（使用线程上下文类加载器，与 `JSONUtil` 一致），过滤 `isAvailable()` 返回 true 的实现。
2. **显式指定**：读取系统属性 `autil.http.provider`，值可为提供者名称（`getProviderName()`）或实现类全限定名；命中时优先返回该实现（不可用或不存在时抛出 `HttpException`）。
3. **优先级排序**：按 `getPriority()` 降序；数值相同按类名升序兜底，保证顺序确定、可复现。
4. **缓存**：静态持有选中提供者单例（与 `JSONUtil.PROVIDER` 一致），首次访问时解析；`HttpProviders.reload()` 可供测试场景重置。
5. **无可用实现**：抛出 `IllegalStateException`，异常消息列出候选 artifact（`http-jhc`、`http-ahc`、`http-ohc`）及引入方式。

优先级建议值（实现模块在 `getPriority()` 中返回，待评审确认）：

| 实现模块 | 提供者名称 | 建议优先级 |
| --- | --- | --- |
| `http-ahc` | `apache` | 300 |
| `http-ohc` | `okhttp` | 200 |
| `http-jhc` | `jdk` | 100 |

> 建议 `http-jhc` 优先级最低，作为零依赖兜底；`http-ahc` 与 `http-ohc` 更高。多实现共存时若对选择结果有明确要求，使用系统属性 `autil.http.provider` 显式指定。

### 6.5 门面 `HttpUtil`

`com.acanx.util.http.HttpUtil`（位于 `http-core`）提供静态方法，内部委托 `HttpProviders.get()`：

| 方法 | 说明 |
| --- | --- |
| `send(HRequest request)` | 发送请求并返回 `HResponse` |
| `sendAsync(HRequest request)` | 异步发送 |
| `execute(HContext context)` | 上下文方式执行 |
| `get(String url)` | GET 快捷方法 |
| `get(String url, Map<String, String> params)` | 带查询参数的 GET |
| `post(String url, String body)` | POST JSON 快捷方法 |
| `post(String url, Map<String, String> header, String body)` | 带请求头的 POST |
| `put(String url, String body)` | PUT 快捷方法 |
| `patch(String url, String body)` | PATCH 快捷方法 |
| `delete(String url)` | DELETE 快捷方法 |
| `setDefaultConfig(HttpClientConfig config)` | 设置全局配置并下发到已加载提供者 |
| `provider()` | 返回当前选中的 `HttpProvider` |
| `availableProviders()` | 返回全部可用提供者列表 |

> **类名冲突说明**：`autil-core` 已存在 `com.acanx.util.HttpUtil`（`HttpURLConnection` 遗留工具，不同包）。本提案门面位于 `com.acanx.util.http` 包，与 `HRequest` 同包；使用方通过 `import com.acanx.util.http.HttpUtil;` 明确引用。长期收敛方案见 §11.3。

---

## 7. 配置设计（`HttpClientConfig`）

### 7.1 配置项

| 配置项 | 类型 | 默认值 | 含义 |
| --- | --- | --- | --- |
| `connectTimeoutMs` | int | 10000 | 连接超时（毫秒） |
| `readTimeoutMs` | int | 15000 | 读取/响应超时（毫秒） |
| `redirectPolicy` | HttpRedirectPolicy | NORMAL | 重定向策略（NEVER / NORMAL / ALWAYS） |
| `proxyHost` | String | null | 代理主机 |
| `proxyPort` | int | 0 | 代理端口（0 表示不使用代理） |
| `sslContext` | javax.net.ssl.SSLContext | null | 自定义 SSL 上下文 |
| `trustManager` | javax.net.ssl.X509TrustManager | null | 信任管理器（OkHttp 需要配套使用；未提供时使用 JVM 默认 TrustManager 作为配套校验器） |
| `hostnameVerifier` | javax.net.ssl.HostnameVerifier | null | 主机名校验器 |
| `maxConnections` | int | 实现默认 | 连接池最大连接数 |
| `maxConnectionsPerRoute` | int | 实现默认 | 单路由最大连接数 |
| `keepAliveMinutes` | int | 实现默认 | 连接保活时长（分钟） |
| `httpVersion` | HttpVersion | HTTP_1_1 | 协议版本偏好 |
| `defaultHeaders` | Map<String, String> | 空 | 全局默认请求头（单次请求头优先覆盖） |
| `userAgent` | String | 实现默认 | 默认 User-Agent |
| `retryOnConnectionFailure` | boolean | false | 连接失败时是否重试 |

### 7.2 无配置时的默认行为

- 不调用 `setDefaultConfig` 时，各实现使用内置默认值：连接超时 10000 毫秒，读取超时 15000 毫秒，与 `BaseHTTP` 现有默认超时一致。
- `HttpClientConfig` 以 builder 形式构建，未设置项取上表默认值，与 `JSONConfig` 的「增量覆盖」语义一致。

### 7.3 配置优先级

单次请求字段（`HRequest.connectTimeout` / `HRequest.readTimeout` / `HRequest.httpVersion`）非默认（大于 0 / 非空）时覆盖 `HttpClientConfig`；`HttpClientConfig` 未设置项覆盖实现内置默认值。

### 7.4 配置支持度矩阵

| 配置项 | `http-jhc` | `http-ahc` | `http-ohc` |
| --- | --- | --- | --- |
| `connectTimeoutMs` | 原生支持 | 原生支持 | 原生支持 |
| `readTimeoutMs` | 映射为请求总超时 | 原生支持 | 原生支持 |
| `redirectPolicy` | 原生支持（NORMAL 与 ALWAYS 在 JDK 中均映射为 NORMAL） | 原生支持 | 原生支持 |
| `proxyHost` | 原生支持 | 原生支持 | 原生支持 |
| `proxyPort` | 原生支持 | 原生支持 | 原生支持 |
| `sslContext` | 原生支持 | 原生支持 | 原生支持 |
| `hostnameVerifier` | 原生支持 | 原生支持（经 `ClientTlsStrategyBuilder` 适配） | 原生支持 |
| `maxConnections` | 不支持（JDK 无连接池上限配置） | 原生支持 | 近似支持（`ConnectionPool` 最大空闲连接数） |
| `maxConnectionsPerRoute` | 不支持 | 原生支持 | 不支持 |
| `keepAliveMinutes` | 不支持 | 原生支持 | 原生支持 |
| `httpVersion` | 原生支持 | 不支持（classic 客户端固定 HTTP/1.1） | 原生支持 |
| `defaultHeaders` | 原生支持（发送前合并） | 原生支持（发送前合并） | 原生支持（发送前合并） |
| `userAgent` | 原生支持 | 原生支持 | 原生支持 |
| `retryOnConnectionFailure` | 不支持 | 近似支持（重试策略） | 原生支持 |

> 不支持项的降级行为：忽略该配置并保持框架默认，不抛异常；`supports(HttpCapability)` 如实声明能力。

### 7.5 超时语义说明

- `HRequest.connectTimeout` / `HttpClientConfig.connectTimeoutMs` 单位为毫秒，语义为建立连接的超时。
- `HRequest.readTimeout` / `HttpClientConfig.readTimeoutMs` 单位为毫秒，语义为等待响应的超时。
- 框架差异：JDK `HttpClient` 的 `HttpRequest.timeout` 是包含连接、发送、响应的**总超时**，只能近似映射 `readTimeout`；Apache HttpClient 与 OkHttp 可分别设置连接超时与响应/读取超时。该差异在支持度矩阵与契约测试中显式记录，不追求跨框架的绝对等价。
- 实现层对单次请求超时的覆盖方式：`http-jhc` 按「协议版本 + 连接超时」缓存 `HttpClient`，读取超时写入 `HttpRequest.Builder.timeout`；`http-ahc` 通过每请求 `RequestConfig` 设置响应超时与（已弃用的）连接超时；`http-ohc` 通过 `OkHttpClient.newBuilder()` 派生客户端覆盖 `connectTimeout` 与 `readTimeout`。

---

## 8. 错误模型

| 场景 | 约定 |
| --- | --- |
| 连接失败（拒绝连接、DNS 失败） | `HResponse.error=true`，写入 `errorMessage` 与 `stackTrace`，`statusCode=0` |
| 连接超时 | `HResponse.error=true`，`errorMessage` 含超时语义，`statusCode=0` |
| 读取/响应超时 | `HResponse.error=true`，`errorMessage` 含超时语义，`statusCode` 为已获取到的状态码或 0 |
| 非 2xx 状态码 | 不属于传输层错误：`error=false`，`statusCode` 原样保留，响应体照常填充 |
| 请求参数非法（url 为空、method 不支持） | 抛出 `HttpException`（非受检） |
| 线程被中断 | 恢复线程中断标志，`HResponse.error=true`，`errorMessage` 记录中断信息 |
| 未引入任何实现模块 | 调用门面时抛出 `IllegalStateException`，消息列出可选 artifact |
| 提供者实例化失败 | 跳过该实现；全部失败时抛出 `IllegalStateException` |

约定细则：

- `send` 不抛出受检异常；`Error` 级别错误（如 `OutOfMemoryError`）不吞掉，正常上抛。
- `errorMessage` 使用框架原始异常消息，不强制统一文案；契约测试只断言非空与包含关键字（如 `timeout`）。
- `stackTrace` 记录异常堆栈文本，格式与 `BaseHTTP` 现有实现一致（逐行 `toString()` 拼接）。

---

## 9. 声明式自动注入机制

### 9.1 使用方式

引入一个实现模块即可：

```xml
<!-- 选择 JDK 内置 HttpClient（零第三方依赖） -->
<dependency>
    <groupId>com.acanx.util</groupId>
    <artifactId>http-jhc</artifactId>
    <version>${autil.version}</version>
</dependency>
```

```xml
<!-- 选择 Apache HttpClient 5 -->
<dependency>
    <groupId>com.acanx.util</groupId>
    <artifactId>http-ahc</artifactId>
    <version>${autil.version}</version>
</dependency>
```

```xml
<!-- 选择 OkHttp -->
<dependency>
    <groupId>com.acanx.util</groupId>
    <artifactId>http-ohc</artifactId>
    <version>${autil.version}</version>
</dependency>
```

代码侧无需任何装配：

```java
HResponse response = HttpUtil.send(
        HRequest.builder()
                .method("POST")
                .url("https://example.com/api/orders")
                .contentType("application/json")
                .body("{\"order_id\":1001}")
                .build());
```

### 9.2 装配与覆盖

- 提供者注册依赖各实现模块的 `META-INF/services/com.acanx.util.http.HttpProvider` 文件。
- 多实现共存：按 §6.4 规则选择；可通过系统属性 `autil.http.provider` 覆盖：

```
-Dautil.http.provider=okhttp
```

或使用全限定类名：

```
-Dautil.http.provider=com.acanx.util.http.impl.OkHttpProvider
```

- **Fat Jar / Shading 注意**：多个实现模块的 `META-INF/services/...HttpProvider` 会被打包工具合并覆盖，使用 `maven-shade-plugin` 时需配置 `ServicesResourceTransformer`；Spring Boot 可执行 jar 默认支持多个 services 文件合并。

### 9.3 与 `autil-json` 机制的对照

| 维度 | `autil-json` | `autil-http`（本提案） |
| --- | --- | --- |
| SPI 接口 | `JSONProvider` | `HttpProvider` |
| 注册文件 | `META-INF/services/com.acanx.util.json.JSONProvider` | `META-INF/services/com.acanx.util.http.HttpProvider` |
| 门面 | `JSONUtil` | `HttpUtil`（`com.acanx.util.http` 包） |
| 优先级来源 | `JSONUtil` 内集中 `PRIORITIES` 表 | 接口 `getPriority()` 由实现自报（推荐），并保留显式系统属性覆盖 |
| 自动装配 | 引入实现模块即生效 | 引入实现模块即生效 |
| 无实现行为 | 抛 `IllegalStateException` | 抛 `IllegalStateException` |

> 相比 `JSONUtil` 的集中优先级表，本提案把优先级放到 `HttpProvider.getPriority()`，新增实现模块无需修改 `http-core`；若评审希望与 `JSONUtil` 完全一致，可改为集中表方案（列为待评审点，→ §16）。

---

## 10. 实现模块设计

### 10.1 `http-jhc`

| 项 | 内容 |
| --- | --- |
| artifactId | `http-jhc` |
| 实现类 | `com.acanx.util.http.impl.JdkHttpProvider` |
| 底层 API | `java.net.http.HttpClient`（JDK 21 内置） |
| 第三方依赖 | 无 |
| 提供者名称 | `jdk` |
| 建议优先级 | 100 |
| 能力声明 | `HTTP_2`、`ASYNC`、`PROXY`、`CUSTOM_SSL`、`REDIRECT` |

实现要点：

- 按 `HttpClientConfig` 构建并缓存 `HttpClient`；配置变更后重建客户端。
- 连接超时映射 `HttpClient.Builder.connectTimeout`；读取超时映射 `HttpRequest.Builder.timeout`（总超时近似）。
- 请求体三分支：字节体 `BodyPublishers.ofByteArray`、字符串体 `BodyPublishers.ofString`、无体 `BodyPublishers.noBody`。
- 响应使用 `BodyHandlers.ofString`；响应头走 `HttpHeaderUtil` 拆分。
- 异步发送覆盖为 `client.sendAsync` 的原生 `CompletableFuture`，并将响应转换回 `HResponse`。
- 既有 `BaseHTTP.execute` 的等价逻辑可作为实现参考，但 `JdkHttpProvider` 不依赖 `BaseHTTP`，两者通过公共工具（`HttpHeaderUtil` / `HttpUrlUtil`）共享规则。
- `InterruptedException` 处理：恢复中断标志，写入 `HResponse.error`，不抛 `RuntimeException`（与 `BaseHTTP` 现有行为差异见 §11.2）。

### 10.2 `http-ahc`

| 项 | 内容 |
| --- | --- |
| artifactId | `http-ahc` |
| 实现类 | `com.acanx.util.http.impl.ApacheHttpProvider` |
| 底层 API | Apache HttpClient 5（`org.apache.httpcomponents.client5:httpclient5`） |
| 第三方依赖 | `httpclient5`（含 `httpcore5` 传递依赖） |
| 提供者名称 | `apache` |
| 建议优先级 | 300 |
| 能力声明 | `CONNECTION_POOL`、`PROXY`、`CUSTOM_SSL`、`REDIRECT` |

实现要点：

- 使用 classic `CloseableHttpClient` 构建客户端：`PoolingHttpClientConnectionManager` 承载连接池与保活配置，`RequestConfig` 承载连接超时、响应超时与重定向开关，`HttpClients.custom()` 注入代理、SSL、默认头。
- 请求构造：`HttpUriRequestBase`（或按方法选择 `HttpGet` / `HttpPost` 等），`StringEntity` / `ByteArrayEntity` 承载请求体，统一使用 `HttpUrlUtil.buildFullUrl` 拼接查询串。
- 响应构造：读取 `statusCode`、全部响应头，实体使用 `EntityUtils.toString`（UTF-8）或按 `Content-Type` 字符集解码；响应头走 `HttpHeaderUtil` 拆分。
- 异常映射：`ConnectTimeoutException` / `SocketTimeoutException` / `IOException` 写入 `HResponse.error`，不抛出受检异常。
- 默认关闭自动重试（`disableAutomaticRetries`），仅在 `retryOnConnectionFailure` 为 true 时保留框架默认重试策略。
- 异步与 HTTP/2：首版基于 classic 同步客户端（固定 HTTP/1.1），不覆盖 `sendAsync`（由接口默认实现包装），能力集合中不声明 `ASYNC` 与 `HTTP_2`；后续可基于 `CloseableHttpAsyncClient` 补齐。
- 资源释放：`close()` 关闭 `CloseableHttpClient`，并允许后续调用重新创建。

### 10.3 `http-ohc`

| 项 | 内容 |
| --- | --- |
| artifactId | `http-ohc` |
| 实现类 | `com.acanx.util.http.impl.OkHttpProvider` |
| 底层 API | OkHttp 4.x 稳定线（`com.squareup.okhttp3:okhttp`） |
| 第三方依赖 | `okhttp`（传递依赖 `kotlin-stdlib`） |
| 提供者名称 | `okhttp` |
| 建议优先级 | 200 |
| 能力声明 | `HTTP_2`、`ASYNC`、`CONNECTION_POOL`、`PROXY`、`CUSTOM_SSL`、`REDIRECT` |

实现要点：

- 按 `HttpClientConfig` 构建并缓存 `OkHttpClient`（`connectTimeout`、`readTimeout`、`callTimeout`、`followRedirects`、`proxy`、`connectionPool`、默认头）。
- 请求构造：`Request.Builder` 设置 url（统一由 `HttpUrlUtil.buildFullUrl` 生成，注意避免对已编码参数二次编码）、请求头（`header` 与 `headers` 合并，支持多值 `addHeader`）、方法与请求体（字节体用 `toRequestBody`，字符串体指定 `MediaType`，无体方法传 null）。
- `GET` / `HEAD` / `DELETE` 按 §5.3 不携带请求体；`PATCH` 等需要请求体时使用 `RequestBody`。
- 响应构造：关闭 `ResponseBody`（try-with-resources），读取 `code`、`headers`、`body.string()`；响应头走 `HttpHeaderUtil` 拆分。
- 异步发送覆盖为 `enqueue` + `CompletableFuture`。
- 异常映射：`IOException`（含 `SocketTimeoutException`）写入 `HResponse.error`。

### 10.4 `HRequest` 字段到三实现的映射矩阵

| `HRequest` 字段 | `http-jhc` | `http-ahc` | `http-ohc` |
| --- | --- | --- | --- |
| `method` | `HttpRequest.Builder.method` | `HttpUriRequestBase` 方法 | `Request.Builder.method` |
| `url` + `params` | `HttpUrlUtil.buildFullUrl` 后转 `URI` | `HttpUrlUtil.buildFullUrl` 后转 `URI` | `HttpUrlUtil.buildFullUrl` 后转 `HttpUrl` |
| `header` | `HttpRequest.Builder.header` | `setHeader` | `Request.Builder.header` |
| `headers` | 逐值 `header` 追加 | `addHeader` | `Request.Builder.addHeader` |
| `cookies` | 拼接 `Cookie` 头 | 拼接 `Cookie` 头 | 拼接 `Cookie` 头 |
| `body` | `BodyPublishers.ofString` | `StringEntity` | `RequestBody.create` |
| `bodyBytes` | `BodyPublishers.ofByteArray` | `ByteArrayEntity` | `RequestBody.create(byte[])` |
| `connectTimeout` | `HttpClient.Builder.connectTimeout` | `ConnectionConfig` 连接超时 | `OkHttpClient.Builder.connectTimeout` |
| `readTimeout` | `HttpRequest.Builder.timeout` | `RequestConfig` 响应超时 | `OkHttpClient.Builder.readTimeout` |
| `httpVersion` | `HttpClient.Builder.version` | 连接管理器协议配置 | `OkHttpClient.Builder.protocols` |
| `versionSchema` | 参与 `HResponse.versionSchema` 判定 | 同左 | 同左 |

> 超时字段的传入粒度因框架而异：JDK 实现的 `HttpRequest.timeout` 天然支持每请求超时（连接超时按「版本 + 超时」缓存客户端）；Apache 通过每请求 `RequestConfig` 覆盖响应超时与连接超时；OkHttp 通过 `OkHttpClient.newBuilder()` 派生客户端覆盖 `connectTimeout` / `readTimeout`。协议版本同理：JDK 按版本缓存客户端，OkHttp 通过 `protocols` 派生，Apache classic 固定 HTTP/1.1。

---

## 11. 向后兼容与迁移

### 11.1 既有能力不变

- `autil-core` 中 `HRequest` / `HResponse` / `HContext` / `BaseHTTP` / `HTTPConst` 保持现状，不删除、不改签名。
- `HRequest` / `HResponse` 的新增扩展（如响应字节体、更多字段）在后续版本追加，遵循「新增字段 + 新增 getter/setter + Builder 新方法」的增量模式。

### 11.2 与 `BaseHTTP` 的行为差异清单

| 差异点 | `BaseHTTP` 现状 | `http-core` 契约 | 处理 |
| --- | --- | --- | --- |
| `HEAD` 请求体 | 允许带体 | 不发送体 | 契约测试按契约断言；`BaseHTTP` 不动 |
| 线程中断 | 抛 `RuntimeException` | 写 `HResponse.error` 并恢复中断标志 | 记录为契约行为；后续委托时统一 |
| 无实现模块 | 内置 JDK 实现 | 无实现时抛 `IllegalStateException` | 使用方显式引入 `http-jhc` 即可 |
| 超时默认值 | 连接 10000 毫秒、读取 15000 毫秒 | 同左 | 保持一致 |
| `versionSchema` | HTTP/2 记 2、其余记 11 | 同左 | 保持一致 |

### 11.3 收敛路径

1. 阶段一：新增 `autil-http` 模块群与 `http-core` 契约，`BaseHTTP` 与旧 `HttpUtil` 不动。
2. 阶段二：`BaseHTTP.execute` 可在检测到可用 `HttpProvider` 时委托 SPI，否则回退到内置 JDK 逻辑（保持行为兼容，由开关控制）。
3. 阶段三：`com.acanx.util.HttpUtil`（旧，`HttpURLConnection`）标记 `@Deprecated` 并给出迁移指引到 `com.acanx.util.http.HttpUtil`；不删除。

---

## 12. 契约测试设计

- `http-core` 提供抽象基类 `AbstractHttpProviderContractTest`，通过 test-jar 共享给三个实现模块。
- 测试服务器：使用 JDK 内置 `com.sun.net.httpserver.HttpServer` 在本地随机端口启动，无需外网与第三方依赖。
- 覆盖断言（一行一个场景）：

| 用例 | 断言要点 |
| --- | --- |
| `getPlain` | `statusCode` 正确、`error=false`、响应体正确、单值响应头进入 `header` |
| `queryParams` | `params` 编码拼接正确（含中文与特殊字符） |
| `postJsonBody` | 请求体按 UTF-8 发送，服务端回显一致 |
| `postByteBody` | 字节体逐字节一致（SHA 校验），`body` 被忽略 |
| `requestHeaders` | 单值与多值请求头均被服务端收到 |
| `cookies` | `cookies` 被拼接为 `Cookie` 请求头且编码正确 |
| `multiValueResponseHeaders` | 多值响应头进入 `headers`，单值头进入 `header`，两边不重复 |
| `non2xxStatus` | `error=false` 且 `statusCode` 原样保留 |
| `connectFailure` | 连接不可达端口返回 `error=true`，`response` 非 null |
| `timeout` | 超时场景返回 `error=true`，`errorMessage` 含超时关键字 |
| `headNoBody` | `HEAD` 不携带请求体 |
| `deleteNoBody` | `DELETE` 不携带请求体 |
| `closeIdempotent` | `HResponse.close()` 重复调用幂等，`isClosed()` 为 true |
| `asyncSend` | `sendAsync` 返回 `CompletableFuture` 且结果与同步一致 |
| `contextExecute` | `execute(HContext)` 回填 `response` 与 `versionSchema` |
| `httpProviderSelection` | 系统属性 `autil.http.provider` 可覆盖默认选择 |

- 各实现模块测试类继承基类并实现 `provider()`；框架特有断言（如 OkHttp 的 `protocols` 设置、Apache 的连接池配置）由子类补充。
- 每个实现模块需验证 SPI 文件存在且 `ServiceLoader` 可发现自身。

---

## 13. 与 `autil-json` 的衔接

- 请求体 JSON 序列化：使用 `JSONUtil.serialize(object)`（下划线风格）或 `JSONUtil.serialize(object, config)`。
- 响应体 JSON 反序列化：使用 `JSONUtil.deserialize(body, clazz)` 或 `JSONUtil.deserialize(body, type, config)`。
- `http-core` 不依赖 `json-core`：HTTP 层不内置 JSON 依赖，调用方按需引入 `autil-json` 模块群；两者通过 `HRequest.body` / `HResponse.body` 字符串解耦。

---

## 14. 扩展与后续阶段

| 阶段 | 内容 |
| --- | --- |
| 阶段一 | `autil-http` 聚合 POM、`http-core` 契约/配置/工具/门面、根 POM 与 CI 接入 |
| 阶段二 | `http-jhc` 实现 + 契约测试 |
| 阶段三 | `http-ahc`、`http-ohc` 实现 + 契约测试 |
| 阶段四 | README / QuickStart 文档、SPI 使用说明、`BaseHTTP` 委托方案评估 |
| 阶段五（可选） | 异步增强、流式响应、`HResponse.bodyBytes` 二进制响应、拦截器链、multipart、重试与熔断 |

后续扩展点（预留，不在本提案实施范围）：

- 拦截器：`HttpInterceptor`（请求前、响应后）抽象，各实现映射到自身拦截机制；
- 流式：`HRequest` / `HResponse` 的流式体通道（需新增模型字段，遵守 §11.1 增量扩展）；
- 新增实现：Jetty Client、Vert.x、AsyncHttpClient 等，仅需实现 `HttpProvider` 并注册 SPI。

---

## 15. 风险登记

| 风险 | 概率 | 影响 | 应对 |
| --- | --- | --- | --- |
| 同包拆分（`autil-core` 与 `http-core` 均含 `com.acanx.util.http`） | 低 | 中 | 记录限制；JPMS 化时合并或迁移子包 |
| 三实现对超时语义不完全等价 | 高 | 低 | 支持度矩阵明示差异，契约测试只断言可统一部分 |
| 多实现共存时选择结果不符合预期 | 中 | 中 | 确定性排序规则 + 系统属性显式指定 + 日志输出选中提供者 |
| OkHttp 传递 `kotlin-stdlib` 增加依赖体积 | 中 | 低 | 文档说明；可选择 `http-jhc` 或 `http-ahc` |
| Fat Jar 合并导致 SPI 文件丢失 | 中 | 高 | 文档提供 `ServicesResourceTransformer` 配置示例 |
| `HRequest.httpVersion` 耦合 JDK 类型 | 中 | 低 | 契约层提供 `HttpVersion` 映射；V2 大版本再收敛 |
| `HttpUtil` 与既有 `com.acanx.util.HttpUtil` 命名混淆 | 中 | 低 | 包名不同 + Javadoc 交叉引用 + 旧类后续 `@Deprecated` |

---

## 16. 待办 / 待评审点

1. 确认模块坐标命名：聚合 `autil-http`，子模块 `http-core`、`http-jhc`、`http-ahc`、`http-ohc`（与 `autil-json` 对齐）。
2. 确认 SPI 接口命名 `HttpProvider` 与门面命名 `com.acanx.util.http.HttpUtil`。
3. 确认优先级方案：实现自报 `getPriority()`（本提案推荐）或沿用 `JSONUtil` 的集中优先级表。
4. 确认优先级建议值：`apache` 300、`okhttp` 200、`jdk` 100。
5. 确认 Apache HttpClient 5 与 OkHttp 的依赖版本（根 POM properties 统一管理，建议 Apache HttpClient 5 最新稳定线、OkHttp 4.x 稳定线）。
6. 确认 `HEAD` 不带体、线程中断写 `error` 两项契约统一是否可接受（相对 `BaseHTTP` 的行为差异）。
7. 确认首版是否包含 `sendAsync` 与 `HttpClientConfig` 全部配置项，还是拆分为两批交付。

---

## 17. 验收标准

- [x] 根 POM 新增 `autil-http` 模块聚合；`autil-http` 聚合 `http-core`、`http-jhc`、`http-ahc`、`http-ohc` 四个子模块
- [x] `http-core` 定义 `HttpProvider`、`HttpCapability`、`HttpVersion`、`HttpRedirectPolicy`、`HttpClientConfig`、`HttpException`、`HttpProviders`、`HttpUtil`、`HttpVersionMapper`、`HttpRequestUtil`、`HttpResponseUtil`
- [x] `autil-core` 定义公共工具 `HttpHeaderUtil`、`HttpUrlUtil`，`BaseHTTP` 内部改为委托
- [x] `http-core` 不引用任何第三方 HTTP 框架类型
- [x] 三个实现模块各自提供 `HttpProvider` 实现与 `META-INF/services/com.acanx.util.http.HttpProvider` 注册文件
- [x] 引入单个实现模块即可通过 `HttpUtil.send(HRequest)` 完成请求，无额外装配代码
- [x] 多实现共存时按「显式系统属性 > 优先级 > 类名」确定性选择
- [x] 未引入实现模块时报错信息明确列出可选 artifact
- [x] 抽象契约测试基类（test-jar）在三个实现模块全部通过，且离线可运行
- [x] 既有 `HRequest` / `HResponse` / `HContext` / `BaseHTTP` 公开 API 无破坏性变更
- [x] 文档（README / QuickStart）补充引入模块与调用示例

---

## 18. 实施记录

### 2026-12-16：autil-http 模块群首版实现已落地

**已实施：**

- ✅ 根 POM 新增 `autil-http` 聚合模块，新增 `httpclient5.version=5.5.2`、`okhttp.version=4.12.1` 两个版本属性
- ✅ `autil-http` 聚合 POM：`http-core`、`http-jhc`、`http-ahc`、`http-ohc`
- ✅ `autil-core` 新增公共工具 `HttpHeaderUtil`（单值/多值响应头拆分、方法带体判定、请求头合并）与 `HttpUrlUtil`（URL 参数拼接）；`BaseHTTP` 内部改为委托这两个工具，公开 API 不变
- ✅ `http-core`：`HttpProvider`、`HttpCapability`、`HttpVersion`、`HttpRedirectPolicy`、`HttpClientConfig`（含 `trustManager` 增量配置项）、`HttpException`、`HttpVersionMapper`、`HttpRequestUtil`、`HttpResponseUtil`、`HttpProviders`、`HttpUtil`
- ✅ `http-core` 无任何第三方 HTTP 框架依赖；test-jar 提供抽象契约测试基类 `AbstractHttpProviderContractTest`（本地 JDK `HttpServer` 驱动，离线可跑，18 个用例）
- ✅ `http-jhc`：`JdkHttpProvider`（提供者名称 `jdk`，优先级 100，支持 HTTP/2、原生异步、代理、自定义 SSL、重定向）；测试 18 用例全部通过
- ✅ `http-ahc`：`ApacheHttpProvider`（提供者名称 `apache`，优先级 300，classic 同步客户端、连接池、代理、自定义 SSL、重定向；首版不声明 `ASYNC` 与 `HTTP_2`）；测试 18 用例全部通过
- ✅ `http-ohc`：`OkHttpProvider`（提供者名称 `okhttp`，优先级 200，HTTP/2、原生异步、连接池、代理、自定义 SSL、重定向）；测试 18 用例全部通过
- ✅ `http-core` 单元测试 9 用例全部通过（工具类、配置、版本映射、错误封装、无提供者与显式指定异常）
- ✅ `autil-core` 原有测试与其余模块编译不受影响；五模块 `package`（含 sources/javadoc/test-jar）构建通过
- ✅ README.md 与 README_CN.md 补充 autil-http 模块引入与调用示例

**与提案的偏差说明：**

| 项 | 提案原定 | 实际实现 | 原因 |
| --- | --- | --- | --- |
| `HttpHeaderUtil` 与 `HttpUrlUtil` 所在模块 | `http-core` | `autil-core`（同包） | 依赖方向 `autil-core` → `http-core` 不可逆，放在 `autil-core` 才能让 `BaseHTTP` 内部委托 |
| `http-ahc` 能力声明 | 含 `ASYNC`（可选） | 仅 `CONNECTION_POOL`、`PROXY`、`CUSTOM_SSL`、`REDIRECT` | 首版为 classic 同步客户端，未实现原生异步与 HTTP/2，不虚报能力 |
| `HttpClientConfig` 配置项 | 无 `trustManager` | 新增 `trustManager`（`X509TrustManager`） | OkHttp 的 `sslSocketFactory` 需要配套 TrustManager；未提供时由 `SSLContext` 内部 TrustManager 负责校验 |
| `HttpProviders` 失败提供者处理 | 跳过失败实现 | 跳过并限制失败次数上限 64 | 避免极端情况下 `ServiceLoader` 迭代异常导致死循环 |

### 2026-12-17：SonarCloud PR #247 问题修复

- ✅ 修复 SonarCloud PR #247 反馈的 26 项问题（认知复杂度重构、switch 分支合并、嵌套三元提取、循环 break/continue 精简、`System.out` 改为 `java.util.logging`、异常捕获范围收敛、`StringBuilder` 判空、未使用导入、`instanceof` 模式匹配、测试中 `Thread.sleep` 改为调度器延迟、字节数组字面量写法）
- ✅ OkHttp 自定义 `SSLContext` 未提供 `TrustManager` 时改用 JVM 默认 `TrustManager` 作为配套校验器，移除空校验的透传 TrustManager
- ✅ 五个模块测试与打包回归通过（`http-core` 9 项、`http-jhc` 18 项、`http-ahc` 18 项、`http-ohc` 18 项、`autil-core` 56 项）
