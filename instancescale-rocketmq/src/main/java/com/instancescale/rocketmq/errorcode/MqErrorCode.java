package com.instancescale.rocketmq.errorcode;

import com.instancescale.model.errorcode.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;

/**
 * MQ 错误码枚举
 * <p>
 * 定义 RocketMQ 模块所有可能的错误类型，实现统一的错误码管理。
 * 每个错误码包含唯一标识和中文描述，便于问题定位和用户提示。
 * </p>
 *
 * <p>错误码分类：
 * <ul>
 *   <li>发送类：SEND_FAILED、SEND_TIMEOUT、PRODUCER_NOT_READY</li>
 *   <li>序列化类：SERIALIZE_FAILED、DESERIALIZE_FAILED</li>
 *   <li>消费类：CONSUME_FAILED</li>
 *   <li>幂等类：IDEMPOTENT_CHECK_FAILED、DUPLICATE_MESSAGE</li>
 *   <li>事务类：TRANSACTION_FAILED</li>
 *   <li>消息校验：INVALID_MESSAGE</li>
 * </ul>
 * </p>
 *
 * <p>错误码使用场景：
 * <ul>
 *   <li>SEND_FAILED - 同步/异步/单向消息发送失败</li>
 *   <li>SERIALIZE_FAILED - MQMessage JSON 序列化失败</li>
 *   <li>DESERIALIZE_FAILED - 消息体 JSON 反序列化失败</li>
 *   <li>CONSUME_FAILED - 消费者业务处理异常</li>
 *   <li>IDEMPOTENT_CHECK_FAILED - 幂等检查失败（消息正在被消费中）</li>
 *   <li>DUPLICATE_MESSAGE - 重复消息（消息已被消费过）</li>
 *   <li>TRANSACTION_FAILED - 事务执行失败或事务消息发送失败</li>
 *   <li>PRODUCER_NOT_READY - 生产者未就绪（RocketMQTemplate 未初始化完成）</li>
 *   <li>INVALID_MESSAGE - 无效消息（消息体为空或格式错误）</li>
 * </ul>
 * </p>
 */
@Getter
@AllArgsConstructor
public enum MqErrorCode implements ErrorCode {
    /** 消息发送失败（同步/异步/单向等通用） */
    SEND_FAILED("SEND_FAILED", "消息发送失败"),
    /** 消息发送超时（Broker 未在指定时间内响应） */
    SEND_TIMEOUT("SEND_TIMEOUT", "消息发送超时"),
    /** 消息序列化失败（消息体无法序列化为 JSON） */
    SERIALIZE_FAILED("SERIALIZE_FAILED", "消息序列化失败"),
    /** 消息反序列化失败（JSON 无法反序列化为目标类型） */
    DESERIALIZE_FAILED("DESERIALIZE_FAILED", "消息反序列化失败"),
    /** 消息消费失败（业务处理异常） */
    CONSUME_FAILED("CONSUME_FAILED", "消息消费失败"),
    /** 幂等检查失败（消息正在被消费中，等待重试） */
    IDEMPOTENT_CHECK_FAILED("IDEMPOTENT_CHECK_FAILED", "幂等检查失败"),
    /** 重复消息（消息已被消费过） */
    DUPLICATE_MESSAGE("DUPLICATE_MESSAGE", "重复消息"),
    /** 事务执行失败（本地事务异常或消息发送失败） */
    TRANSACTION_FAILED("TRANSACTION_FAILED", "事务执行失败"),
    /** 生产者未就绪（RocketMQTemplate 未初始化完成） */
    PRODUCER_NOT_READY("PRODUCER_NOT_READY", "生产者未就绪"),
    /** 无效的消息（消息体为空或格式错误） */
    INVALID_MESSAGE("INVALID_MESSAGE", "无效的消息");

    private final String errorCode;
    private final String errorMsg;

    @Override
    public String getErrorCode() {
        return errorCode;
    }

    @Override
    public String getErrorMsg() {
        return errorMsg;
    }
}