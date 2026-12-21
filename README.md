# cjsq-ai-chat（Web 层）

`cjsq-ai-chat` 的 Web 层源码：Spring Boot 3 + MyBatis + Druid + Redis + Dify，提供 Controller、Filter、配置、统一响应/异常处理与工具类。

> **公开版说明**：本仓库为对外公开版本。配置文件中的真实凭据已全部脱敏（Dify API Key、MySQL/Redis 密码、阿里云 OSS AccessKey/Secret、阿里云 NLS AppKey、环信 App 密钥、秒验 AppKey/Secret、Druid 监控口令等），替换为环境变量占位符或示例值；演示页面中的业务域名也已替换为占位域名。`target/` 构建产物未纳入版本管理。

## 目录结构

- `src/main/java/com/cjsq/chat/` — Controller、Filter、Config、Advice、Util 等源码
- `src/main/resources/` — `application.yml` 与各 `*.properties` 配置模板
- `config/dify_chat_demo.html` — 接口签名/调用示例页面
- `pom.xml` — 本模块 POM（`parent` 指向 `../cjsq-ai-chat-parent/pom.xml`，并依赖 `cjsq-ai-chat-commons`、`cjsq-ai-chat-service` 等同工程模块）

## 构建与运行

1. 本目录是从 `cjsq-ai-chat` 多模块工程拆出的 Web 层模块；单独构建前需补齐 parent 工程及 `commons`、`service` 等同级模块。
2. 按需设置配置：`application.yml` 中已改为环境变量占位符（如 `REDIS_HOST`、`REDIS_PASSWORD`、`MYSQL_HOST`、`MYSQL_USERNAME`、`MYSQL_PASSWORD`、`SECVERIFY_APP_KEY`、`SECVERIFY_APP_SECRET`、`EASEMOB_ORG_NAME`、`EASEMOB_APP_NAME`、`EASEMOB_CLIENT_ID`、`EASEMOB_CLIENT_SECRET`、`EASEMOB_DEFAULT_USER_PASSWORD`、`DRUID_LOGIN_USERNAME`、`DRUID_LOGIN_PASSWORD` 等）；`DifyConfig.properties`、`OssConfig.properties`、`NlsConfig.properties` 中的 `REPLACE_WITH_YOUR_*` 请替换为自己的真实值（建议通过部署时外部配置覆盖，不要提交回仓库）。
3. 准备自己的 MySQL 数据库与 Redis 后，用 Maven 打包并启动主类 `com.cjsq.chat.AiChatApplication`。
