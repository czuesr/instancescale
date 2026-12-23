# 本地消息表 — instancescale-rocketmq

## 概述

本地消息表（Local Message Table）是一种基于数据库 + MQ 的可靠消息最终一致性方案。核心思想：业务操作和消息写入在同一个本地事务中完成，由定时任务将消息异步转发到 MQ，保证"业务成功 → 消息必达"。

相比 RocketMQ 事务消息，本地消息表的最大优势是**状态可见**：每条消息的生命周期（PENDING → SENT → COMPLETED / FAILED）都记录在数据库里，可以随时查询、重试、补偿。

---

## 架构

```
┌─ 业务方 (@Transactional) ──────────────────────────────────────┐
│                                                                 │
│  localMessageTemplate.sendInTransaction(                        │
│      businessKey, topic, tag, body,                             │
│      () -> { /* 业务操作: insert user, insert token */ }       │
│  );                                                             │
│                                                                 │
│  ① 序列化 body → JSON                                          │
│  ② INSERT local_message (status=PENDING)                       │
│  ③ 执行业务 Runnable                                            │
│  ④ 业务成功 → 事务提交                                         │
│     业务失败 → 标记 FAILED + 抛异常                             │
└─────────────────────────────────────────────────────────────────┘
                                    │
                                    ▼
┌─ LocalMessageRelayTask ── @Scheduled(fixedDelay = 5000) ─────┐
│                                                                │
│  每 5 秒轮询 PENDING 消息                                       │
│  ① 反序列化 body (ClassName → Jackson)                         │
│  ② MessageProducer.send(topic, tag, MQMessage)                │
│  ③ UPDATE status=SENT, last_send_time=NOW()                   │
│  ④ 失败 → retryCount++ → 指数退避 / 达上限标记 FAILED          │
└────────────────────────────────────────────────────────────────┘
                                    │
                                    ▼
┌─ LocalMessageCompensationTask ── @Scheduled(fixedDelay = 60000) ┐
│                                                                  │
│  每 60 秒补偿 PENDING/SENT 超时（默认 30 分钟）的消息 → FAILED    │
│  不处理业务回滚，只标记状态；                                   │
│  业务方如需回滚，在补偿任务中扩展或由消费者发送补偿消息          │
└──────────────────────────────────────────────────────────────────┘
```

---

## 状态机

```
                    ┌──────────┐
    写入事务 ──────→│ PENDING  │
                    └────┬─────┘
                         │
                   relay 发送成功
                         │
                         ▼
                    ┌──────────┐
                    │  SENT    │──── Consumer 处理成功 ──→ ┌───────────┐
                    └────┬─────┘                           │ COMPLETED │
                         │                                 └───────────┘
                   超过 30 分钟无确认
                    ┌────┴─────┐
                    │          │
                    ▼          ▼
             FAILED     触发补偿（业务扩展）

  ┌──── 重试路径 ──────┐
  │                    │
  ▼                    │
PENDING ── 失败 ──→ PENDING (retryCount++, next_retry_time)
                     │
                retryCount >= maxRetries
                     │
                     ▼
                  FAILED
```

---

## 包结构

```
com.instancescale.rocketmq.template.localmessage
├── annotation/
│   ├── EnableLocalMessage.java         // 启用本地消息功能
│   ├── EnableLocalMessageFull.java     // 启用本地消息 + @EnableScheduling
│   └── EnableLocalMessageScan.java     // 指定扫描 Repository 实现类所在包
├── config/
│   ├── LocalMessageAutoConfiguration.java       // 自动装配所有 Bean
│   └── LocalMessageComponentScanRegistrar.java  // 扫描注册器
├── core/
│   ├── LocalMessageTemplate.java       // 业务方入口：sendInTransaction / complete / fail
│   ├── LocalMessageRepository.java     // 仓储接口（业务方实现，对接数据库）
│   ├── LocalMessageSerializer.java     // 序列化器接口（默认 JSON）
│   └── JsonLocalMessageSerializer.java // Jackson 实现
├── entity/
│   └── LocalMessage.java              // 消息实体（框架层 POJO）
├── task/
│   ├── LocalMessageRelayTask.java     // 定时转发任务
│   └── LocalMessageCompensationTask.java // 定时补偿任务
└── exception/
    └── LocalMessageException.java     // 异常类
```

---

## 快速开始

### 1. 启用

```java
@SpringBootApplication
@EnableLocalMessageFull   // 包含 @EnableLocalMessage + @EnableScheduling
public class ApiServer {
    public static void main(String[] args) {
        SpringApplication.run(ApiServer.class, args);
    }
}
```

### 2. 配置

```yaml
instancescale:
  rocketmq:
    local-message:
      enabled: true                     # 必须：启用本地消息
      relay-interval-ms: 5000           # 转发间隔（默认 5000ms）
      compensation-interval-ms: 60000   # 补偿间隔（默认 60000ms）
      stuck-timeout-minutes: 30         # 卡住超时（默认 30min）
```

### 3. 实现 Repository

创建 `LocalMessageRepository` 的实现，桥接框架实体与业务数据库：

```java
@Component
public class LocalMessageRepositoryImpl implements LocalMessageRepository {

    private final YourMessageDao yourMessageDao;

    @Override
    public void save(LocalMessage message) {
        // 将 LocalMessage 转换为你的 PO，保存到 local_message 表
        YourMessagePo po = convert(message);
        yourMessageDao.save(po);
        message.setId(String.valueOf(po.getId()));  // 回写 ID
    }

    @Override
    public void update(LocalMessage message) {
        YourMessagePo po = convert(message);
        yourMessageDao.updateById(po);
    }

    @Override
    public List<LocalMessage> findPendingMessages(int limit, OffsetDateTime now) {
        // 查询 status=PENDING AND (next_retry_time IS NULL OR next_retry_time <= now)
    }

    @Override
    public List<LocalMessage> findStuckMessages(String status, OffsetDateTime deadline, int limit) {
        // String 参数是枚举名: "PENDING" / "SENT"
        // 查询 status=枚举值 AND last_send_time < deadline
    }

    @Override
    public void complete(String businessKey, String topic) {
        // UPDATE status=COMPLETED WHERE businessKey=? AND topic=? AND status=SENT
    }

    @Override
    public void fail(String businessKey, String topic, String reason) {
        // UPDATE status=FAILED, error_message=? WHERE businessKey=? AND topic=? AND status=SENT
    }

    // ... 其他方法
}
```

### 4. 发送消息

```java
@Transactional(rollbackFor = Exception.class)
public void register(String phone, String nickname, String password, String email) {
    // ... 准备业务数据和消息体 ...

    localMessageTemplate.sendInTransaction(
        userNo,                             // businessKey
        "user-register-topic",              // topic
        "user-registered",                  // tag
        body,                               // 消息体（任意对象）
        () -> {
            userPoService.save(userPo);      // 业务操作
            tokenPoService.save(tokenPo);
        }
    );
    // 方法返回时消息已在 local_message 表中（PENDING），
    // RelayTask 会在 5 秒内转发到 MQ
}
```

### 5. 确认 / 标记失败（消费者中调用）

```java
// 业务成功 → 标记 COMPLETED
localMessageTemplate.complete(businessKey, topic);

// 业务永久失败 → 标记 FAILED + 发送补偿消息
localMessageTemplate.fail(businessKey, topic, "余额不足");
```

---

## 框架 vs 业务方职责

| 职责 | 框架（instancescale-rocketmq） | 业务方（instancescale-template） |
|------|------------------------|--------------------------|
| 消息实体定义 | `LocalMessage`（框架层 POJO） | — |
| 序列化 | `LocalMessageSerializer` → `JsonLocalMessageSerializer` | 可通过 SPI 替换 |
| 数据库读写 | — | 实现 `LocalMessageRepository` |
| 定时转发 | `LocalMessageRelayTask` | — |
| 定时补偿 | `LocalMessageCompensationTask` | — |
| 业务写入消息 | `LocalMessageTemplate.sendInTransaction()` | 调用模板方法 |
| 消费者确认 | — | 调用 `localMessageTemplate.complete()` / `fail()` |
| 补偿/回滚逻辑 | 只标记 FAILED | 扩展补偿或发补偿消息回滚 |

---

## 配置属性说明

| 属性 | 默认值 | 说明 |
|------|--------|------|
| `instancescale.rocketmq.local-message.enabled` | `false` | 启用本地消息功能 |
| `instancescale.rocketmq.local-message.relay-interval-ms` | `5000` | 定时转发间隔（毫秒） |
| `instancescale.rocketmq.local-message.compensation-interval-ms` | `60000` | 定时补偿间隔（毫秒） |
| `instancescale.rocketmq.local-message.stuck-timeout-minutes` | `30` | PENDING/SENT 卡住超时（分钟） |

---

## 和事务消息的对比

| 对比项 | 事务消息（RocketMQ） | 本地消息表（本框架） |
|--------|-------------------|-------------------|
| 消息状态可见 | ❌ Broker 内部不可查 | ✅ `SELECT * FROM local_message` |
| 重试策略 | MQ 默认（固定间隔） | 自定义：指数退避，可配次数 |
| 补偿机制 | 需额外实现 | 内置补偿任务（可扩展回滚） |
| 回查机制 | RocketMQ Broker 负责 | 无回查，relay + 补偿兜底 |
| 框架依赖 | 依赖 MQ 事务特性 | 依赖数据库 + 定时任务 |
| HTTP 线程阻塞 | ✅ 不阻塞 | ✅ 不阻塞 |

---

## DDL 参考

```sql
CREATE TABLE IF NOT EXISTS local_message (
    id                  int8         NOT NULL,
    -- BasePo 通用字段：create_user_no, create_time, modify_time, version, deleted ...
    business_key        varchar(128) NOT NULL,
    message_body        text         NOT NULL,
    body_class_name     varchar(256) NOT NULL,
    topic               varchar(128) NOT NULL,
    tag                 varchar(128),
    status              int2         DEFAULT 0   NOT NULL,  -- 0=PENDING 1=SENT 2=COMPLETED 3=FAILED
    retry_count         int4         DEFAULT 0   NOT NULL,
    max_retries         int4         DEFAULT 3   NOT NULL,
    error_message       text,
    last_send_time      timestamp,
    next_retry_time     timestamp,
    CONSTRAINT local_message_pkey PRIMARY KEY (id)
);
CREATE INDEX idx_local_message_status ON local_message (status, next_retry_time);
CREATE INDEX idx_local_message_business_key ON local_message (business_key, topic);
```
