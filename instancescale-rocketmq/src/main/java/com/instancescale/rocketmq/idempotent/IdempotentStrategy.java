package com.instancescale.rocketmq.idempotent;

/**
 * 幂等策略接口
 * <p>
 * 定义消息消费幂等的分布式锁操作契约。
 * 实现类（如 {@link RedisIdempotentStrategy}）负责在分布式环境下保证消息不被重复消费。
 * </p>
 *
 * <p>幂等状态机：
 * <pre>
 * NOT_CONSUMED --[tryMarkConsuming]--> CONSUMING --[markConsumed]--> CONSUMED
 *                                    CONSUMING --[markFailed]-----> NOT_CONSUMED（可重试）
 * </pre>
 * </p>
 *
 * <p>操作说明：
 * <ul>
 *   <li>tryMarkConsuming - 尝试获取消费锁（CAS 操作），成功返回 true</li>
 *   <li>markConsumed - 消费成功后标记为已消费（更新状态 + 设置过期时间）</li>
 *   <li>markFailed - 消费失败后释放锁（允许重试）</li>
 *   <li>isConsumed - 查询消息是否已消费</li>
 * </ul>
 * </p>
 */
public interface IdempotentStrategy {

    /**
     * 尝试标记消息为"消费中"（获取分布式锁）
     *
     * @param idempotentKey  幂等键
     * @param consumingExpire 消费中状态过期时间（秒），防止死锁
     * @return true 表示获取成功，false 表示锁已被持有
     */
    boolean tryMarkConsuming(String idempotentKey, long consumingExpire);

    /**
     * 标记消息为"已消费"
     *
     * @param idempotentKey  幂等键
     * @param expireSeconds   已消费状态过期时间（秒）
     */
    void markConsumed(String idempotentKey, long expireSeconds);

    /**
     * 标记消费失败（释放锁）
     * <p>消费失败后释放锁，允许消息重试消费。</p>
     *
     * @param idempotentKey 幂等键
     */
    void markFailed(String idempotentKey);

    /**
     * 查询消息是否已消费
     *
     * @param idempotentKey 幂等键
     * @return true 表示已消费
     */
    boolean isConsumed(String idempotentKey);

    /**
     * 消费状态枚举
     */
    enum ConsumeStatus {
        /** 未消费 */
        NOT_CONSUMED,
        /** 消费中（锁已持有） */
        CONSUMING,
        /** 已消费 */
        CONSUMED
    }
}
