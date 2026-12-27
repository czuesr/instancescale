# Security Policy

## Supported versions

当前维护线是 `1.0-SNAPSHOT`。正式发布后会在本文件列出受支持的版本。

## Reporting a vulnerability

请不要通过公开 Issue 报告安全问题。

在仓库开通前，请通过项目维护者私下报告，并包含：

- 受影响模块与版本
- 复现步骤
- 影响范围
- 是否已有缓解措施

我们会确认收悉，并在修复可用后协调披露。

## 默认安全边界

- 默认 `instancescale.security.bind-user-no-header=false`，不读取明文 `userNo`。网关模式需显式打开，并配置 `instancescale.security.gateway-token`，由网关写入 `X-InstanceScale-Gateway-Token`。
- 模板只接受登录令牌，不信任明文身份头。Redis 中只保存令牌哈希。
- `/metrics/json` 默认开启，并且只允许本机访问。生产环境应设置 `instancescale.monitor.api.enabled=false`。
- `/actuator/prometheus` 默认只接受本机和内网来源。模板生产 profile 默认只暴露 `health` 与 `info`。
- 本地 Compose 与模板默认密码、演示账号、字段加密密钥只用于本机开发。生产必须替换 `DB_PASSWORD`、`REDIS_PASSWORD`、MinIO 密钥和 `TEMPLATE_FIELD_KEY`（`openssl rand -base64 32`）。`prod` profile 会拒绝这些本地默认值，并拒绝演示账号 `13800000001` 登录。
- 本地 Nacos 集群关闭鉴权，Compose 端口只绑定 `127.0.0.1`。其中的 token 与 identity 默认值不能用于生产。
