# InstanceScale Template

开箱模板：用户登录、商品、订单、本地消息、文件上传、Feign 自调用与操作日志。用来对照如何把 InstanceScale 接到自己的业务服务。

完整启动步骤见仓库根目录 [GETTING-STARTED.md](../GETTING-STARTED.md)。

## 模块

| 模块 | 职责 |
|---|---|
| `instancescale-api` | HTTP / Feign 契约、DTO、枚举、MQ 消息体 |
| `instancescale-apiserver` | 启动类、Controller、登录令牌、Knife4j |
| `instancescale-bizservice` | 用例编排、消费者 |
| `instancescale-infrastructure` | PO / DAO / 本地消息仓储 |

## 本地运行

```bash
mvn -B -Pall install
docker compose --profile deps up -d
mvn -B -f instancescale-template/pom.xml clean test package
java -jar instancescale-template/instancescale-apiserver/target/instancescale-apiserver-1.0.0-SNAPSHOT.jar
```

演示账号只用于本机开发：手机号 `13800000001`，密码 `Demo@123456`。`prod` profile 会拒绝该账号登录。

- 文档：http://localhost:8080/doc.html
- 健康检查：http://localhost:8080/actuator/health
- 登录：`POST /api/user/login`
- 商品：`GET /api/product/get?id=1`
- 下单：`POST /api/order/create`
- 上传：登录后 `POST /api/file/upload`
- 下载：登录后 `GET /api/file/download?url=`
- 退出全部会话：`POST /api/user/logout-all`

数据库脚本：[`sql.sql`](sql.sql)。