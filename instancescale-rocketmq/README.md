# instancescale-rocketmq

统一的 Producer / Consumer，加上本地消息表和 Redis 消费幂等。目标是：业务事务提交之后消息最终进 Broker；同一条消息在多实例下只被成功消费一次。

坐标：`io.instancescale:instancescale-rocketmq:1.0-SNAPSHOT`。前缀 `instancescale.rocketmq`。发送超时默认 3000ms，发送重试 2 次（`RocketMQProperties`）。

## 三条发送路径

| 路径 | 类 | 何时用 |
|---|---|---|
| 普通发送 | `core/producer/DefaultMessageProducer.java` | 丢了可以接受，或上游已有自己的补偿 |
| 事务消息 | `core/producer/DefaultTransactionalMessageProducer.java` + `template/transaction/TransactionListenerAdapter.java` | Broker 回查本地事务 |
| 本地消息表 | `template/localmessage/core/LocalMessageTemplate.java` | 业务行和消息行同一数据库事务 |

本地消息表路径：`sendInTransaction` 在同一 `@Transactional` 里先 `save(PENDING)`，再跑业务 `Runnable`。业务失败把消息标 `FAILED` 并抛 `LocalMessageException`，事务一起回滚。

中继不在请求线程里：

```text
LocalMessageRelayTask          默认每 5s（relay-interval-ms）
  findPendingMessages(100)
  claimForSend                 多实例：PENDING → SENDING；失败则跳过
  MessageProducer.send
  成功 → SENT
  失败 → CAS SENDING→PENDING，指数退避 2^retryCount * 5 秒，耗尽 → FAILED
```

`LocalMessageRepository` 由业务库实现，并且必须实现 `claimForSend` 和 `rescheduleSending`。`claimForSend` 直接返回 true 会让多副本重复发送。`rescheduleSending` 必须带 `status=SENDING` 条件，避免重试写回覆盖 SENT / COMPLETED。状态在 `LocalMessageStatusEnum`，补偿任务是 `LocalMessageCompensationTask`。

消息落成 `FAILED` 之后才会回调可选的 `LocalMessageFailedHandler`：中继重试耗尽，或补偿任务把卡住的 PENDING / SENT 标失败，并且 `updateByMessageId` 返回成功。业务实现该接口回滚不会再投递的副作用，例如释放秒杀库存。实现必须幂等，并自行记录异常。多个 Bean 由 `CompositeLocalMessageFailedHandler` 按 `@Order` 逐个调用，单个失败不影响其余。`SENDING` 超时只回退 `PENDING`，不触发回调。没有实现时行为与以前相同。

## 消费

业务 Consumer 继承：

- `core/consumer/AbstractMessageConsumer.java` — 集群竞争消费
- `AbstractOrderlyMessageConsumer.java` — 顺序
- `AbstractBroadcastMessageConsumer.java` — 广播

流程：反序列化 → 可选幂等 → `handleMessage` → 失败按 `maxReconsumeTimes` 重试 → 死信 `dlg/AbstractDeadLetterHandler.java`。

幂等 SPI 是 `IdempotentStrategy`，注解 `@Idempotent` 由 `IdempotentAspect` 包一层。默认实现 `RedisIdempotentStrategy`：

| 脚本 | 作用 | RTT |
|---|---|---|
| `TRY_MARK_SCRIPT` | `SETNX` + `EXPIRE`，值为 `CONSUMING` | 1 |
| `MARK_CONSUMED_SCRIPT` | CAS 到 `CONSUMED` | 1 |
| `MARK_FAILED_SCRIPT` | 仅当仍是 `CONSUMING` 时删除，允许重试 | 1 |

键前缀来自配置。业务库准备好仓库后用 `EnableLocalMessage` 打开扫描（`LocalMessageAutoConfiguration`、`RocketMqRedisIdempotentAutoConfiguration`）。中继、发送超时和幂等 RTT 见 [HOTPATH.md](../HOTPATH.md)。
