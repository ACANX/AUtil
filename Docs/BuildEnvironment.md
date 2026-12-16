# 构建环境说明

本文档记录 AUtil 多模块工程的构建环境要求，重点是 **Maven 最低版本要求** 及其判定依据。

## 一、版本要求汇总

| 组件 | 最低版本 | 说明 |
| --- | --- | --- |
| JDK | 21 | 根 `pom.xml` 中 `<java.version>21</java.version>`，同时作为 `maven.compiler.source` 与 `maven.compiler.target` |
| Maven | 3.9.2 | 由依赖插件的 `prerequisite` 取最高值得到，瓶颈为 `central-publishing-maven-plugin` 0.12.0 |
| Maven 推荐版本 | 3.10.3 | 本机当前默认版本，见第五节 |

补充说明：

- 仅执行编译、测试、打包等本地构建时，Maven 的实际门槛为 **3.9.0**，受 `flatten-maven-plugin` 1.10.1 与 `maven-surefire-plugin` 3.7.0 约束。
- 执行发布到 Maven 中央仓库（`sonatype-oss-release` profile）时，门槛升至 **3.9.2**，受 `central-publishing-maven-plugin` 0.12.0 约束。
- 因此工程统一的 Maven 最低版本按 **3.9.2** 执行，避免同一套环境在不同阶段表现不一致。

## 二、Maven 最低版本的判定依据

各插件声明的最低 Maven 版本如下，逐项核对自插件自身的 `META-INF/maven/plugin.xml` 中 `requiredMavenVersion`，或插件 POM 中 `prerequisites.maven`。

| 插件 | 插件版本 | 最低 Maven 版本 | 生效阶段 |
| --- | --- | --- | --- |
| `flatten-maven-plugin` | 1.10.1 | 3.9.0 | 所有构建（根 POM `build/plugins`） |
| `central-publishing-maven-plugin` | 0.12.0 | 3.9.2 | 发布（`sonatype-oss-release` profile） |
| `maven-surefire-plugin` | 3.7.0 | 3.9.0 | 测试 |
| `maven-compiler-plugin` | 3.16.0 | 3.6.3 | 编译 |
| `maven-source-plugin` | 3.4.0 | 3.6.3 | 源码包 |
| `maven-javadoc-plugin` | 3.12.0 | 3.6.3 | 文档 |
| `maven-gpg-plugin` | 3.2.8 | 3.6.3 | 签名 |
| `maven-jar-plugin` | 3.5.1 | 3.6.3 | 打包 |
| `maven-deploy-plugin` | 3.2.0 | 3.6.3 | 部署 |

### 如何复核

查看插件的 `requiredMavenVersion`：

```sh
unzip -p <本地仓库>/org/codehaus/mojo/flatten-maven-plugin/1.10.1/flatten-maven-plugin-1.10.1.jar META-INF/maven/plugin.xml | grep requiredMavenVersion
unzip -p <本地仓库>/org/sonatype/central/central-publishing-maven-plugin/0.12.0/central-publishing-maven-plugin-0.12.0.jar META-INF/maven/plugin.xml | grep requiredMavenVersion
```

查看插件 POM 中的 `prerequisites`：

```sh
grep -A2 "<prerequisites>" <本地仓库>/org/apache/maven/plugins/maven-compiler-plugin/3.16.0/maven-compiler-plugin-3.16.0.pom
```

本机本地仓库路径为 `D:\Dev\Maven\Repository`（见 `D:\Dev\ApacheMaven\conf\settings.xml` 中 `<localRepository>`）。

注意区分：部分插件 POM 同时存在 `<mavenVersion>` 属性，那是**构建该插件自身时所用的 Maven 版本**，不是使用门槛；使用门槛只看 `prerequisites.maven` 与 `plugin.xml` 的 `requiredMavenVersion`。

## 三、低于最低版本的典型报错

### 1. `flatten-maven-plugin` 版本门槛

```
[ERROR] Failed to execute goal org.codehaus.mojo:flatten-maven-plugin:1.10.1:flatten (flatten) on project autil:
The plugin org.codehaus.mojo:flatten-maven-plugin:1.10.1 requires Maven version 3.9.0
```

处理方式：升级 Maven 至不低于本文件第一节给出的最低版本。

### 2. `central-publishing-maven-plugin` 版本门槛

发布阶段报 `required Maven version 3.9.2` 一类错误，与上一条同源，处理方式相同。

### 3. 离线模式报错（与版本无关）

```
[ERROR] Unresolveable build extension: Plugin org.sonatype.central:central-publishing-maven-plugin:0.12.0
or one of its dependencies could not be resolved: Cannot access alimaven
(https://maven.aliyun.com/repository/public/) in offline mode ...
```

该报错是 `mvn -o`（离线模式）且本地仓库缺少该插件所致，与 Maven 版本无关，去掉 `-o` 联网解析即可。

## 四、常用构建命令

```sh
# 编译指定模块及其依赖模块
mvn -pl autil-core -am compile

# 运行指定模块测试
mvn -pl autil-core -am test

# 全量编译（跳过测试）
mvn -DskipTests compile
```

## 五、本机环境配置记录

本机原默认 Maven 为 `D:\Dev\ApacheMaven`（根目录版本），2026-12-16 已切换到 `D:\Dev\ApacheMaven\V3.10.3`。

修改对象为 **Windows 系统级环境变量**（注册表位置 `HKLM\SYSTEM\CurrentControlSet\Control\Session Manager\Environment`，修改时需管理员权限）。

| 变量 | 原值 | 现值 |
| --- | --- | --- |
| 系统 `Path` 中的 Maven 条目 | `D:\Dev\ApacheMaven\bin` | `D:\Dev\ApacheMaven\V3.10.3\bin` |
| `M2_HOME` | `D:\Dev\ApacheMaven` | `D:\Dev\ApacheMaven\V3.10.3` |
| `MAVEN_HOME` | `D:\Dev\ApacheMaven` | `D:\Dev\ApacheMaven\V3.10.3` |

注意事项：

- 系统 `Path` 保持 `REG_EXPAND_SZ` 类型，仅替换 Maven 对应条目，其余条目保持不变。
- 修改后已广播 `WM_SETTINGCHANGE`，**新开终端**生效；已运行的终端与进程仍持有旧环境变量，需要重开。
- 系统 `Path` 中同时存在 `D:\Dev\ApacheMaven\V4.0.0` 目录，未被引用，不影响默认版本。

### 校验命令与结果

```powershell
# 查看系统级变量
[Environment]::GetEnvironmentVariable('M2_HOME', 'Machine')
[Environment]::GetEnvironmentVariable('Path', 'Machine') -split ';' | Where-Object { $_ -match 'ApacheMaven' }

# 新开终端后确认版本
mvn -v
```

| 校验项 | 结果 |
| --- | --- |
| `mvn -v` 的版本行 | `Apache Maven 3.10.3 (4234abdc589185140e07bdddc1df8641e20288df)` |
| `Maven home` | `D:\Dev\ApacheMaven\V3.10.3` |
| `M2_HOME` | `D:\Dev\ApacheMaven\V3.10.3` |
| `MAVEN_HOME` | `D:\Dev\ApacheMaven\V3.10.3` |
| 系统 `Path` 中 Maven 条目 | `D:\Dev\ApacheMaven\V3.10.3\bin` |
| `mvn -pl autil-core -am compile` | 构建成功，无报错 |

### 回滚方式

环境变量备份文件：`G:\tmp\PI\D-Code-JavaCode-AUtil\maven-switch\env-backup.reg`。

双击导入该文件，或执行下列命令后重开终端：

```sh
reg import "G:\tmp\PI\D-Code-JavaCode-AUtil\maven-switch\env-backup.reg"
```

## 六、相关文件

| 文件 | 说明 |
| --- | --- |
| `pom.xml` | 根 POM，定义 JDK 版本与各插件版本属性 |
| `autil-core/pom.xml` | `autil-core` 模块 POM |
| `.github/workflows/CICD.yml` | CI 构建工作流，CI 环境使用其自带的 Maven |
| `Docs/DevSpec/GitHubActionWorkflowSpec.md` | GitHub Action 工作流规范 |
