# 长事务问题说明与解决

## 什么是长事务

`@Transactional` 包裹的方法内，所有数据库操作共享**同一个数据库连接**和**同一个事务**。事务从 `@Transactional` 开始，到方法结束才提交，这期间连接被一直占用。

```java
@Transactional(rollbackFor = Exception.class)   // ← 事务开始
public void register(...) {
    localMessageTemplate.sendInTransaction(      // ← 写 local_message (PENDING)
        ...,
        () -> {
            userPoService.save(userPo);          // ← 写 template_user
            tokenPoService.save(tokenPo);        // ← 写 token
        }
    );
}                                                // ← 事务提交
```

事务内做了 3 次 INSERT，数据库连接持有时间 = 3 次 INSERT 的总耗时。

---

## 长事务的代价

### 1. 连接池耗尽

```
连接池 10 个连接
每个 register 事务耗时 50ms
QPS 200 时 → 同时需要的连接 = 200 × 0.05 = 10 → 连接池打满
后续请求全部排队等待连接 → RT 飙升 → 雪崩
```

### 2. 锁竞争

- PostgreSQL 行级锁：`INSERT` 不会锁行，但有唯一索引（如 `phone`、`email`）。并发插入相同手机号时，后到的连接要等到前一个事务提交才能发现冲突
- 如果表上有外键、触发器、序列生成，锁的范围更大

### 3. 死锁概率增加

长事务持有的锁越多、时间越长，与其他事务碰撞的概率越大。死锁检测触发回滚，浪费已做的所有工作。

### 4. 主从延迟

长事务提交产生大量 WAL 日志，从库重放这些日志有延迟。后续读请求打到从库可能读不到刚写入的数据。

---

## 典型场景中到底有多"长"

当前 `register` 方法：
- 3 次 INSERT（`local_message` + `template_user` + `token`）
- 如果 DB 和 MQ 在同一台机器，网络延迟≈0
- 3 次 INSERT 耗时 ≈ 1-3ms
- 这是**短事务**，不是长事务

**什么时候变成真正的问题？**

| 场景 | 耗时 | 结论 |
|------|------|------|
| 3 次 INSERT（当前） | 1-3ms | ✅ 安全 |
| + 发邮件/短信 | +200-500ms | ⚠️ 变长 |
| + 调第三方 API（风控、实名） | +1-5s | ❌ 长事务 |
| + 图片处理/文件上传 | +1-10s | ❌ 严禁放事务里 |

原则：**事务内只做数据库写操作**，IO 密集型操作（网络调用、文件处理）必须移出事务。

---

## 当前架构下的解耦方案

### 方案一：事务内只写消息，业务数据移到 Consumer

```java
// Producer - 只写消息
@Transactional(rollbackFor = Exception.class)
public void register(String phone, String nickname, String password, String email) {
    String userNo = UUID.randomUUID().toString().replace("-", "");
    UserRegisterMqBody body = new UserRegisterMqBody();
    body.setUserNo(userNo);
    // ... 只塞必要字段，不包括 UserPo/TokenPo

    localMessageTemplate.sendInTransaction(
            messageId, userNo, topic, tag, body,
            () -> {}  // 空的 Runnable，什么也不做
    );
}

// Consumer - 写业务数据
public class UserRegisterConsumer ... {
    @Override
    protected ConsumeResult handleMessage(UserRegisterMqBody body, MessageContext ctx) {
        userPoService.save(userPo);     // 在 Consumer 中写
        tokenPoService.save(tokenPo);   // 在 Consumer 中写
        return SUCCESS;
    }
}
```

**优点**：Producer 事务极短（只 INSERT 一条），不存在长事务问题
**缺点**：用户注册成功到数据可见有延迟（relay 转发 + consumer 处理）

### 方案二：事务内写业务数据 + 消息（当前方案），长操作移出事务

```java
// Service 层
public void register(String phone, String nickname, String password, String email) {
    // 1. 事务内：写 DB + 写消息
    saveUserAndMessage(phone, nickname, password, email);

    // 2. 事务外：调用第三方
    CompletableFuture.runAsync(() -> sendWelcomeEmail(userNo));
    CompletableFuture.runAsync(() -> callRiskControlApi(userNo));
}

@Transactional(rollbackFor = Exception.class)
public void saveUserAndMessage(...) {
    localMessageTemplate.sendInTransaction(...);
}
```

**优点**：保持数据一致性，长操作异步执行
**缺点**：需要显式拆分方法

### 方案三：缩窄事务边界

```java
// 不好的做法：整个方法 @Transactional
@Transactional
public void register(...) {
    saveUser(userPo);                       // INSERT
    saveToken(tokenPo);                     // INSERT
    sendWelcomeEmail(userNo);               // HTTP 调用 ← 灾难
    localMessageTemplate.saveMessage(...);  // INSERT
}
```

```java
// 好的做法：只包裹必要的 DB 操作
public void register(...) {
    saveUserAndMessage(userPo, tokenPo, body);  // 事务内：只做 DB 写
    sendWelcomeEmail(userNo);                   // 事务外：非 DB 操作
}

@Transactional
public void saveUserAndMessage(...) {
    userPoService.save(userPo);
    tokenPoService.save(tokenPo);
    localMessageTemplate.saveMessage(...);
}
```

---

## 如何判断事务是否太长

```yaml
# application-dev.yml
spring:
  datasource:
    hikari:
      # 连接池监控
      pool-name: InstanceScalePool
      maximum-pool-size: 20

logging:
  level:
    com.zaxxer.hikari: DEBUG            # 连接池日志
    org.springframework.jdbc: DEBUG      # 事务边界日志
```

观察日志：
```
HikariPool-1 - Pool stats (total=20, active=5, idle=15, waiting=0)
HikariPool-1 - Pool stats (total=20, active=15, idle=5, waiting=3)  ← 连接不够了
```

当 `active` 接近 `maximum-pool-size` 时，说明事务持有连接时间过长。

---

## 总结

| 策略 | 适用场景 | 一致性 | 延迟 |
|------|---------|--------|------|
| 事务内只写消息，Consumer 写业务 | 写操作多/第三方调用多 | 最终一致 | 秒级 |
| 事务内写业务+消息，长操作异步 | 写操作少，有非 DB 调用 | 强一致 | 毫秒级 |
| 缩窄事务边界 | 已有固定代码结构 | 强一致 | 毫秒级 |

当前 `register` 方法的 3 次 INSERT 属于**短事务**（<5ms），不是问题。建议保持当前方案不变，**等真的出现耗时操作时再拆分**。如果未来需要加发邮件、调风控、上传文件等，参考方案一或方案二。
