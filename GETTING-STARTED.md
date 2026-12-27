# Getting Started

这份文档面向第一次接入 InstanceScale 的开发者。目标是：安装框架、启动依赖、跑通模板，并看到业务指标。

## 1. 环境

- JDK 17（本地也可用 21）
- Maven 3.9+
- Spring Boot 4.1.4 / Spring Cloud 2025.1.6 / Spring Cloud Alibaba 2025.1.0.0。兼容说明见 [UPGRADE.md](UPGRADE.md)。
- Docker（用来起 PostgreSQL、Redis、RocketMQ、MinIO 和监控）

当前坐标是 `1.0-SNAPSHOT`，需要先安装到本地仓库。Maven Central 发布步骤见 [RELEASING.md](RELEASING.md)。

## 2. 安装框架

```bash
git clone https://github.com/czuesr/instancescale.git
cd instancescale
mvn -B -Pall install
mvn -B -f instancescale-template/pom.xml clean test package
```

Windows 也可以：

```powershell
.\scripts\up.ps1
```

`up.ps1` / `up.sh` 会跑框架测试、打包模板；Docker 可用时还会拉起依赖。

业务项目如果自己导入 Spring Cloud BOM，先导入 `instancescale-parent`，或至少先导入 `resilience4j-bom` 2.4.0。Spring Cloud 2025.1.6 会把多数 Resilience4j 构件锁在 2.3.0。说明见 [UPGRADE.md](UPGRADE.md)。

## 3. 启动本地依赖

```bash
docker compose --profile deps up -d
```

Nacos 三节点集群需要和模板依赖一起启动。默认 `java -jar` 不连接 Nacos：

```bash
docker compose --profile deps --profile nacos up -d
java -jar instancescale-template/instancescale-apiserver/target/instancescale-apiserver-1.0.0-SNAPSHOT.jar --spring.profiles.active=nacos
```

三个节点的本机端口是 `8848`、`8858`、`8868`，只绑定 `127.0.0.1`。集群验收脚本是 `scripts/cluster-smoke.sh` 或 `scripts/cluster-smoke.ps1`。本地集群关闭了 Nacos 客户端、运维和控制台鉴权，Compose 里的 token 与 identity 默认值只适合本机验证。生产环境要打开鉴权，并换成独立的 `NACOS_AUTH_TOKEN`、`NACOS_AUTH_IDENTITY_KEY` 和 `NACOS_AUTH_IDENTITY_VALUE`。

默认：

- PostgreSQL `localhost:5432`，库名 `instancescale_user`，用户 `postgres`，密码来自 `POSTGRES_PASSWORD`（默认 `instancescale`）
- Redis `localhost:6379`，密码来自 `REDIS_PASSWORD`（默认 `instancescale`）
- RocketMQ NameServer `127.0.0.1:9876`，Broker `127.0.0.1:10911`（Compose 会预创建模板 Topic）
- MinIO 兼容对象存储 `localhost:9000`，控制台 `localhost:9001`，默认账号 `instancescale` / `instancescale`。Compose 使用 `pgsty/silo`，因为 `minio/minio` 已不能匿名拉取。桶默认禁止匿名下载，文件走登录后的 `/api/file/download`
- 多实例部署时为每个副本设置不同的 `INSTANCESCALE_WORKER_ID`（0-31）

首次创建 Postgres 卷时，Compose 会自动执行 `instancescale-template/sql.sql`，写入表结构和演示数据（商品 `id=1`、用户 `U-DEMO-001`）。

已有数据卷不会重跑初始化脚本。改过 SQL、唯一索引或表对不上时，先重建：

```bash
docker compose --profile deps down -v
docker compose --profile deps up -d
```

模板会读取同样的环境变量。

## 4. 启动示例服务

```bash
java -jar instancescale-template/instancescale-apiserver/target/instancescale-apiserver-1.0.0-SNAPSHOT.jar
```

默认配置面向本地开箱：不强制 `dev` profile。生产环境使用：

```bash
java -jar instancescale-template/instancescale-apiserver/target/instancescale-apiserver-1.0.0-SNAPSHOT.jar --spring.profiles.active=prod
```

验证：

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/actuator/info
curl "http://localhost:8080/api/product/get?id=1"
curl "http://localhost:8080/api/product/list?currentPage=1&pageSize=10"
```

本地默认暴露 `/actuator/prometheus`（本机和内网可抓取）与 `/metrics/json`（仅本机）。生产 profile 默认只开放 `health` 与 `info`。Compose 发布的依赖端口绑定在 `127.0.0.1`。

接口文档：http://localhost:8080/doc.html

时间字段按 UTC 存储并以 ISO-8601（带 `Z`）返回。JDBC 会话会执行 `SET TIME ZONE 'UTC'`。已有数据卷不会重跑初始化脚本；改过时区或表结构后请 `docker compose --profile deps down -v` 再启动。

`GET /api/product/get?id=1` 带 `@Monitored("product.get")`，指标会出现在 Prometheus 输出中。

用户与订单接口需要登录令牌。演示账号手机号 `13800000001`，密码 `Demo@123456`：

```bash
curl -X POST http://localhost:8080/api/user/login \
  -H "Content-Type: application/json" \
  -d "{\"phone\":\"13800000001\",\"password\":\"Demo@123456\"}"
```

把返回的 `token` 放到后续请求：

```bash
curl -H "Authorization: Bearer <token>" "http://localhost:8080/api/user/get?id=1"
```

创建订单必须带收货地址（会扣库存并写入本地消息表，随后由中继任务发到 RocketMQ）：

```bash
curl -X POST http://localhost:8080/api/order/create \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d "{\"productId\":1,\"quantity\":1,\"address\":\"demo street\"}"
```

订单演示流转（均为当前登录用户自己的订单）：

```bash
curl -X POST "http://localhost:8080/api/order/pay?id=<orderId>" -H "Authorization: Bearer <token>"
curl -X POST "http://localhost:8080/api/order/ship?id=<orderId>" -H "Authorization: Bearer <token>"
curl -X POST "http://localhost:8080/api/order/complete?id=<orderId>" -H "Authorization: Bearer <token>"
curl -X POST "http://localhost:8080/api/order/cancel?id=<orderId>" -H "Authorization: Bearer <token>"
```

待支付可取消并回补库存。支付默认走 `mock` 通道，不需要商户号；也可以传 `channel`。发货、确认收货仍按状态机推进。`POST /api/user/update` 会写入操作日志，可用 `GET /api/user/logs` 查看。修改密码：`POST /api/user/password`，成功后该用户全部令牌失效，需要重新登录。

注册必须提供 11 位手机号，以及 8 到 64 位且同时包含字母和数字的密码。注册成功会直接返回访问令牌。空邮箱和空昵称按未填写处理。Windows 下建议把 JSON 写到文件再用 `curl --data-binary @login.json`。模板默认不信任明文 `userNo` 请求头；网关模式请同时配置 `instancescale.security.gateway-token`。账号冻结后，已发出的登录令牌立即失效。

登录后可上传、下载文件，并用 Feign 自调用验证：

```bash
curl -X POST http://localhost:8080/api/file/upload \
  -H "Authorization: Bearer <token>" \
  -F "file=@./examples/upload.txt"
curl -H "Authorization: Bearer <token>" \
  "http://localhost:8080/api/file/download?url=<upload-url>"
curl -H "Authorization: Bearer <token>" http://localhost:8080/api/user/peer
curl -X POST http://localhost:8080/api/user/logout-all -H "Authorization: Bearer <token>"
```

已有数据卷需要补手机号哈希列。首次升级可执行：

```sql
ALTER TABLE template_user ADD COLUMN IF NOT EXISTS phone_hash varchar(64);
ALTER TABLE template_user ADD COLUMN IF NOT EXISTS email_hash varchar(64);
```

启动后模板会把历史明文迁移成密文。也可以直接 `docker compose --profile deps down -v` 重建。

## 5. 接到自己的服务

```xml
<dependency>
    <groupId>io.instancescale</groupId>
    <artifactId>instancescale-boot-starter</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>
```

```yaml
spring:
  application:
    name: order-service
  data:
    redis:
      host: 127.0.0.1
      password: ${REDIS_PASSWORD:instancescale}

instancescale:
  security:
    gateway-token: ${INSTANCESCALE_SECURITY_GATEWAY_TOKEN:}
  ratelimit:
    mode: redis
    algorithm: sliding
  lock:
    distributed-lock-prefix: "dl:"
    prevent-duplication-prefix: "pd:"
```

启用本地消息表时，业务必须实现 `LocalMessageRepository`，并提供带 `message_id` 的 `local_message` 表。模板里的 `TemplateLocalMessageRepository` 可以直接对照。

业务埋点：

```java
@Monitored("order.create")
public OrderResDTO create(OrderCreateDTO req) { ... }
```

## 6. 本地监控看板

先保证应用在 `8080` 提供 `/actuator/prometheus`，再执行：

```bash
docker compose --profile observe up -d
```

- Prometheus: http://localhost:9090
- Grafana: http://localhost:3000 （`admin` / `admin`）

## 7. 生产前检查

- 打开 `instancescale.security.bind-user-no-header` 时，必须设置 `INSTANCESCALE_SECURITY_GATEWAY_TOKEN`
- 设置 `DB_PASSWORD`、`REDIS_PASSWORD`、`MINIO_ENDPOINT`、`MINIO_ACCESS_KEY`、`MINIO_SECRET_KEY`
- 设置 `TEMPLATE_FIELD_KEY`：用 `openssl rand -base64 32` 生成 32 字节 Base64 密钥。本地默认演示密钥只适合本机开发，`prod` profile 会拒绝该默认值，也会拒绝数据库、Redis、MinIO 的本地默认口令
- 生产环境关闭演示账号登录。`prod` profile 会拒绝 `13800000001` 登录
- 生产环境设置 `instancescale.monitor.api.enabled=false`，关闭 `/metrics/json`
- 生产 profile 默认只暴露 `health` 与 `info`；如需 Prometheus，在内网打开。默认过滤器只接受本机和内网来源
- Redis 使用独立密码，不要沿用示例默认值
- 多实例任务依赖 Redis/Redisson；没有 Redisson 时 `@AutoJob` 会在每个副本执行
- RocketMQ Broker 的 `brokerIP1` 在本地 Compose 里是 `127.0.0.1`，只适合宿主机上的模板进程

容量数字以你自己的压测为准。本仓库不提供集群 QPS 承诺。
