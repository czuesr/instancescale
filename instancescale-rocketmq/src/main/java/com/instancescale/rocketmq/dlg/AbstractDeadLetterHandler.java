package com.instancescale.rocketmq.dlg;

import com.instancescale.rocketmq.core.consumer.AbstractMessageConsumer;
import com.instancescale.rocketmq.core.consumer.MessageContext;
import com.instancescale.rocketmq.core.consumer.MessageHandler;
import lombok.extern.slf4j.Slf4j;

/**
 * 死信消息处理器抽象基类
 * <p>
 * 继承 AbstractMessageConsumer 并实现 DeadLetterHandler，提供死信消息处理的模板方法。
 * 默认禁用幂等检查（死信消息无需幂等），支持告警通知。
 * </p>
 *
 * <p>处理流程：
 * <ol>
 *   <li>记录死信消息日志</li>
 *   <li>调用 handleDeadLetter() 执行业务处理</li>
 *   <li>判断是否需要告警（needAlert）</li>
 *   <li>发送告警通知（sendAlert）</li>
 * </ol>
 * </p>
 *
 * <p>异常处理：
 * <ul>
 *   <li>业务处理异常：调用 onHandleError() 兜底处理</li>
 *   <li>异常处理后返回 SUCCESS（避免死信消息重试）</li>
 * </ul>
 * </p>
 *
 * @param <T> 消息体类型
 */
@Slf4j
public abstract class AbstractDeadLetterHandler<T> extends AbstractMessageConsumer<T>
        implements DeadLetterHandler<T> {

    /**
     * 禁用幂等检查
     * <p>死信消息无需幂等，每个实例都应处理。</p>
     */
    @Override
    protected boolean enableIdempotent(){
        return super.enableIdempotent();
    }

    /**
     * 消息处理入口
     * <p>记录死信消息日志，执行业务处理，发送告警通知。</p>
     *
     * @param body    消息体
     * @param context 消息上下文
     * @return 消费结果（始终返回 SUCCESS，避免死信消息重试）
     */
    protected MessageHandler.ConsumeResult handleMessage(T body, MessageContext context) {
        try {
            log.warn("[DLQ] 收到死信消息: topic={}, messageId={}, msgId={}, reconsumeTimes={}",
                    context.getTopic(),
                    context.getMessageId(),
                    context.getMsgId(),
                    context.getReconsumeTimes());
            handleDeadLetter(body, context);
            if (needAlert(body, context)) {
                String alertMessage = getAlertMessage(body, context);
                sendAlert(alertMessage, body, context);
            }
            log.info("[DLQ] 死信消息处理完成: messageId={}", context.getMessageId());
            return MessageHandler.ConsumeResult.SUCCESS;
        } catch (Exception e) {
            log.error("[DLQ] 死信消息处理失败: messageId=" + context.getMessageId() + ", error=" + e, e);
            onHandleError(body, context, e);
            return MessageHandler.ConsumeResult.SUCCESS;
        }
    }
    /**
     * 发送告警通知
     * <p>默认实现为记录错误日志，子类可覆盖此方法实现飞书、钉钉等告警。</p>
     *
     * @param alertMessage 告警消息内容
     * @param message      消息体
     * @param context      消息上下文
     */
    protected void sendAlert(String alertMessage, T message, MessageContext context) {
        log.error("[DLQ-ALERT] {}", alertMessage);
    }
    /**
     * 处理异常回调
     * <p>默认实现为记录错误日志，子类可覆盖此方法实现自定义异常处理。</p>
     *
     * @param message 消息体
     * @param context 消息上下文
     * @param e       异常
     */
    protected void onHandleError(T message, MessageContext context, Exception e) {
        log.error("[DLQ] 死信处理异常, 已跳过: messageId=" + context.getMessageId() + ", error=" + e, e);
    }
}