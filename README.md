<p align="center">
	<a href="https://docs.acanx.com/Java/AUtil/index.html"><img src="https://github.com/ACANX/AUtil/blob/V0.1.x/logo.png" width="20%" title="Logo"></a>
</p>
<h1 align="center">AUtil Library</h1>


## AUtil Library

AUtil (ACANX-Util) ACANX open source tool library, encapsulating common tool methods related to strings, files, IO, collections, dates, times, HTTP/2, JSON, properties, IP addresses, URLs, threads, operating systems, images, message digests, encoding, and decoding

[README_CN.md](./README_CN.md)

### Install

- AUtil Maven Artifact GAV

```xml
<!--  https://repo1.maven.org/maven2/com/acanx/util/autil-core/      -->
<!--  https://mvnrepository.com/artifact/com.acanx.util/autil-core   -->
<dependency>
  <groupId>com.acanx.util</groupId>
  <artifactId>autil-core</artifactId>
  <version>1.3.1</version>
</dependency>
```

### HTTP (autil-http)

`autil-http` provides the `HttpProvider` SPI and reuses `HRequest` / `HResponse` from `autil-core`. Add one implementation module and the provider is auto-injected via `ServiceLoader`:

| Module | Description |
| --- | --- |
| `http-core` | SPI contract, configuration, utilities and `HttpUtil` facade |
| `http-jhc` | JDK `HttpClient` implementation (no third-party dependencies) |
| `http-ahc` | Apache HttpClient 5 implementation |
| `http-ohc` | OkHttp implementation |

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

### Java API Docs

- [AUtil Online API Docs](https://docs.acanx.com/Java/AUtil/index.html) 
- [Alternative Docs Address](https://apidoc.gitee.com/ACANX/AUtil)

### Branch

- V0.1.x  for JDK8

- V0.2.x  for JDK11

- V0.3.x  for JDK17

- V0.4.x  for JDK21

- V0.5.x  for JDK25

- V0.6.x  for JDK29

- V0.7.x  for JDK33

- V0.8.x  for JDK37

- V0.9.x  for JDK41

- V1.0.x  for JDK8

- V1.1.x  for JDK11

- V1.2.x  for JDK17

- V1.3.x  for JDK21

- V1.4.x  for JDK25

- V1.5.x  for JDK29

- V1.6.x  for JDK33

- V1.7.x  for JDK37

- V1.8.x  for JDK41

- V1.9.x  for JDK45

- V2.x  for JDK25

### Requirements

- Minimum JDK version requirement: JDK8
- It is recommended to upgrade to JDK11 for better results

# Referance
- [AUtil Overview - Sonatype](https://central.sonatype.com/artifact/com.acanx.util/autil/overview)
- [AUtil - MvnRepository](https://mvnrepository.com/artifact/com.acanx.util/autil)
- [AUtil-Core - MvnRepository](https://mvnrepository.com/artifact/com.acanx.util/autil-core)
