package com.instancescale.model.mq;

import java.io.Serializable;

/**
 * 消息队列消息体基类。
 * <p>
 * 所有MQ消息体都应继承此类，提供统一的序列化支持。
 * 通过实现 {@link Serializable} 接口确保消息可在网络间传输和持久化。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 定义具体的消息体
 * public class OrderMessage extends BaseMqBody {
 *     private Long orderId;
 *     private String orderNo;
 *     private BigDecimal amount;
 * }
 *
 * // 发送消息
 * rabbitTemplate.convertAndSend("exchange", "routingKey", orderMessage);
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/5/23  17:49
 */
public abstract class BaseMqBody implements Serializable {

    /**
     * 序列化版本号，用于保证序列化和反序列化的兼容性。
     */
    private static final long serialVersionUID = 1L;
}
