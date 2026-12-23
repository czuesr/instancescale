package com.instancescale.rocketmq.template.transaction;

import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.model.mq.BaseMqBody;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.message.MQSendResult;
import com.instancescale.rocketmq.errorcode.MqErrorCode;
import com.instancescale.rocketmq.template.MQTemplate;
import org.springframework.util.StringUtils;

/**
 * 带事务上下文的 MQ 消息发送器
 * <p>
 * 封装事务消息的发送逻辑，结合 {@link BaseTxContext} 实现事务结果的透传。
 * 在本地事务执行成功后，从上下文中获取业务返回值；发送失败时抛出明确的异常。
 * </p>
 *
 * <p>设计意图：
 * <ul>
 *   <li>将 MQ 发送与业务上下文解耦：业务方只需关心 BaseTxContext 的写入</li>
 *   <li>发送失败时优先透传业务异常（InstanceScaleException），保证异常链完整性</li>
 *   <li>支持 tag 可选的发送方式</li>
 * </ul>
 * </p>
 *
 * <p>使用示例：
 * <pre>
 * BaseTxContext{@literal <}OrderResult{@literal >} ctx = new BaseTxContext{@literal <>{@literal >}();
 * sender.send(spec, ctx, mqBody);
 * OrderResult result = ctx.getResult();  // 获取事务执行结果
 * </pre>
 * </p>
 */
public class TransactionalContextMqSender {
    private final MQTemplate mqTemplate;

    public TransactionalContextMqSender(MQTemplate mqTemplate) {
        this.mqTemplate = mqTemplate;
    }

    /**
     * 发送事务消息并返回事务上下文中的业务结果
     * <p>
     * 发送流程：
     * <ol>
     *   <li>构建 MQMessage 并设置 businessKey</li>
     *   <li>根据是否携带 tag 调用不同的发送方法</li>
     *   <li>发送失败时从上下文提取异常并抛出</li>
     *   <li>发送成功时返回事务执行器设置的业务结果</li>
     * </ol>
     * </p>
     *
     * <p>异常处理策略：
     * <ul>
     *   <li>优先透传业务异常（InstanceScaleException），保证异常链完整性</li>
     *   <li>其次透传包装的业务异常（cause instanceof InstanceScaleException）</li>
     *   <li>兜底使用配置的错误信息或默认错误码（TRANSACTION_FAILED）</li>
     * </ul>
     * </p>
     *
     * @param spec      事务消息发送规格
     * @param txContext 事务上下文（用于传递业务结果和异常）
     * @param mqBody    消息体
     * @param <T>       业务结果类型
     * @return 事务上下文中的业务结果
     * @throws InstanceScaleException 发送失败或事务执行失败时抛出
     */
    public <T> T send(TransactionalMqSendSpec spec, BaseTxContext<T> txContext, BaseMqBody mqBody) {
        // 构建 MQ 消息体
        MQMessage<BaseMqBody> mqMessage = MQMessage.of(mqBody, spec.businessKey());
        // 根据 tag 是否存在选择不同的发送路径
        MQSendResult sendResult = StringUtils.hasText(spec.tag())
                ? mqTemplate.sendInTransaction(spec.topic(), spec.tag(), mqMessage, spec.executor(), txContext)
                : mqTemplate.sendInTransaction(spec.topic(), mqMessage, spec.executor(), txContext);

        // 发送失败时处理异常
        if (!sendResult.isSuccess()) {
            Throwable err = txContext.getError();
            // 优先透传业务异常（InstanceScaleException）
            if (err instanceof InstanceScaleException ke) {
                throw ke;
            }
            // 透传包装的业务异常
            if (err != null && err.getCause() instanceof InstanceScaleException ke) {
                throw ke;
            }
            // 兜底使用配置的错误信息或默认错误码
            String fallback = StringUtils.hasText(spec.failUreDetailWhenNotCommitted())
                    ? spec.failUreDetailWhenNotCommitted()
                    : MqErrorCode.TRANSACTION_FAILED.getErrorMsg();
            throw new InstanceScaleException(MqErrorCode.TRANSACTION_FAILED, err != null ? err.getMessage() : fallback, err);
        }
        // 返回事务上下文中的业务结果
        return txContext.getResult();
    }
}
