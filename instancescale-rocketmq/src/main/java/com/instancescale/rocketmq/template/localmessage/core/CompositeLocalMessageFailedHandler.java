package com.instancescale.rocketmq.template.localmessage.core;

import com.instancescale.rocketmq.template.localmessage.entity.LocalMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Objects;

/**
 * 依次调用全部 {@link LocalMessageFailedHandler}。
 * <p>
 * 单个处理器抛出的异常会被捕获并记录，不影响其余处理器，也不影响定时任务继续扫描。
 * 没有注册任何处理器时 {@link #onFailed(LocalMessage)} 为空操作。
 * </p>
 */
@Slf4j
public class CompositeLocalMessageFailedHandler implements LocalMessageFailedHandler {

    private final List<LocalMessageFailedHandler> handlers;

    /**
     * @param handlers 业务补偿处理器，允许 null 或空列表
     */
    public CompositeLocalMessageFailedHandler(List<LocalMessageFailedHandler> handlers) {
        if (handlers == null || handlers.isEmpty()) {
            this.handlers = List.of();
            return;
        }
        this.handlers = handlers.stream().filter(Objects::nonNull).toList();
    }

    /**
     * 按 {@code @Order} 收集当前容器中的处理器。没有 Bean 时等价于空列表。
     *
     * @param handlers Spring 可选注入；允许 null
     */
    public CompositeLocalMessageFailedHandler(ObjectProvider<LocalMessageFailedHandler> handlers) {
        this(handlers == null ? List.of() : handlers.orderedStream().toList());
    }

    @Override
    public void onFailed(LocalMessage message) {
        for (LocalMessageFailedHandler handler : handlers) {
            try {
                handler.onFailed(message);
            } catch (Exception ex) {
                log.warn("[CompositeLocalMessageFailedHandler] handler failed: messageId={}, handler={}",
                        message == null ? null : message.getMessageId(),
                        handler.getClass().getName(), ex);
            }
        }
    }
}
