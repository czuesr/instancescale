package com.instancescale.rocketmq.template.transaction;

import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

/**
 * 事务上下文基类
 * <p>
 * 在事务消息流程中，用于在本地事务执行器（{@link TransactionExecutor}）和消息发送方之间传递结果和异常。
 * 业务方可在事务执行器中通过 context.setResult() 设置返回值，
 * 发送方通过 context.getResult() 获取业务结果。
 * </p>
 *
 * <p>线程安全说明：
 * 此对象在单个事务流程中使用（通过 ThreadLocal 传递），无需额外同步。
 * </p>
 *
 * @param <T> 业务结果类型
 */
@Data
public class BaseTxContext<T> {
    /** 事务执行成功后的业务返回值（由 TransactionExecutor 设置） */
    private T result;
    /** 事务执行过程中捕获的异常（由 TransactionListenerAdapter 设置） */
    private Throwable error;
}