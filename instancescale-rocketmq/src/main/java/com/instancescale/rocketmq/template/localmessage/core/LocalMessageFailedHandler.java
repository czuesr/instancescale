package com.instancescale.rocketmq.template.localmessage.core;

import com.instancescale.rocketmq.template.localmessage.entity.LocalMessage;

/**
 * 本地消息 FAILED 补偿回调。
 * <p>
 * 状态已落库为 FAILED 之后调用，用于回滚不会再投递的业务副作用（例如释放秒杀库存）。
 * 实现必须幂等。同一个 messageId 可能因重启或重复扫描被回调多次。
 * 实现应自行吞掉并记录异常；框架也会按处理器隔离异常。
 * </p>
 *
 * <p>触发点：
 * <ul>
 *   <li>中继任务重试次数耗尽</li>
 *   <li>补偿任务将卡住的 PENDING 或 SENT 标记为 FAILED</li>
 * </ul>
 * SENDING 超时回退 PENDING 不会回调。
 * </p>
 */
@FunctionalInterface
public interface LocalMessageFailedHandler {

    /**
     * 状态已持久化为 FAILED 之后调用。必须幂等，并自行吞掉或记录异常。
     *
     * @param message 已标记为 FAILED 的本地消息
     */
    void onFailed(LocalMessage message);
}
