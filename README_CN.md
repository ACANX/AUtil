<p align="center">
	<a href="https://docs.acanx.com/Java/AUtil/index.html"><img src="https://github.com/ACANX/AUtil/blob/V0.1.x/logo.png" width="20%" title="Logo"></a>
</p>
<h1 align="center">AUtil 工具库</h1>


## AUtil 工具库

AUtil(ACANX-Util) ACANX开源的工具库，封装了字符串、文件、IO、集合、日期、时间、HTTP/2、JSON、properties、IP地址、URL、线程、操作系统、图像、消息摘要、编码、解码相关的通用工具方法

[README.md](./README.md)

### Install

- Maven 构件 GAV

```xml
<!--  https://repo1.maven.org/maven2/com/acanx/util/autil-core/      -->
<!--  https://mvnrepository.com/artifact/com.acanx.util/autil-core   -->
<dependency>
  <groupId>com.acanx.util</groupId>
  <artifactId>autil-core</artifactId>
  <version>1.3.1</version>
</dependency>
```

### HTTP 模块（autil-http）

`autil-http` 提供 `HttpProvider` SPI，并复用 `autil-core` 中的 `HRequest` / `HResponse`；引入任一实现模块即通过 `ServiceLoader` 自动注入：

| 模块 | 说明 |
| --- | --- |
| `http-core` | SPI 契约、配置、工具与 `HttpUtil` 门面 |
| `http-jhc` | JDK `HttpClient` 实现（零第三方依赖） |
| `http-ahc` | Apache HttpClient 5 实现 |
| `http-ohc` | OkHttp 实现 |

```xml
<dependency>
  <groupId>com.acanx.util</groupId>
  <artifactId>http-jhc</artifactId>
  <version>1.3.2</version>
</dependency>
```

```java
HResponse response = HttpUtil.send(HRequest.builder()
        .url("https://example.com/api")
        .build());
```

### 开发文档

- [在线文档](https://docs.acanx.com/Java/AUtil/index.html)
- [备用地址](https://apidoc.gitee.com/ACANX/AUtil)

### 分支

- V0.1.x  for JDK8

- V0.2.x  for JDK11

- V0.3.x  for JDK17

- V0.4.x  for JDK21

- V0.5.x  for JDK25

- V1.0.x  for JDK8

- V1.3.x  for JDK21

- V2.x    for JDK25



### 使用要求

- JDK最低版本要求：JDK8

- 建议升级到JDK11及以上版本,效果更佳
