package com.instancescale.rocketmq.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.model.inter.BaseByteEnum;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 本地消息状态枚举
 * <p>
 * 定义本地消息表中消息的四种状态，实现状态流转的类型安全。
 * 使用 BaseByteEnum 接口支持与数据库整型字段的映射。
 * </p>
 *
 * <p>状态流转：
 * <pre>
 * PENDING(0) --[Relay claim]--> SENDING(4) --[发送成功]--> SENT(1) --[消费确认]--> COMPLETED(2)
 * PENDING(0) --[重试耗尽]--> FAILED(3)
 * SENDING(4) --[发送失败]--> PENDING(0) / FAILED(3)
 * SENT(1)    --[超时未确认]--> FAILED(3)（补偿任务）
 * SENDING(4) --[卡住超时]--> PENDING(0)（补偿回退，可再 claim）
 * </pre>
 * </p>
 *
 * <p>状态说明：
 * <ul>
 *   <li>PENDING(0) - 待发送：消息已保存到本地消息表，等待 RelayTask 中继到 MQ</li>
 *   <li>SENT(1) - 已发送：消息已发送到 MQ，等待消费者确认</li>
 *   <li>COMPLETED(2) - 已完成：消息已被消费者成功消费</li>
 *   <li>FAILED(3) - 发送失败：重试次数耗尽或补偿任务标记</li>
 *   <li>SENDING(4) - 发送中：已被某实例 claim，防止多实例重复投递</li>
 * </ul>
 * </p>
 *
 * <p>数据库映射：
 * 使用 LocalMessageStatusEnumTypeHandler 进行枚举值与数据库整型字段的转换。
 * </p>
 */
@Getter
@AllArgsConstructor
public enum LocalMessageStatusEnum implements BaseByteEnum {

    /** 待发送：消息已保存到本地消息表，等待 RelayTask 中继到 MQ */
    PENDING((byte) 0, "待发送"),
    /** 已发送：消息已发送到 MQ，等待消费者确认 */
    SENT((byte) 1, "已发送"),
    /** 已完成：消息已被消费者成功消费 */
    COMPLETED((byte) 2, "已完成"),
    /** 发送失败：重试次数耗尽或补偿任务标记 */
    FAILED((byte) 3, "发送失败"),
    /** 发送中：Relay claim 占用，多实例互斥 */
    SENDING((byte) 4, "发送中");


    private static final Map<Byte, LocalMessageStatusEnum> map = new HashMap<>(8);

    static {
        for (LocalMessageStatusEnum e : LocalMessageStatusEnum.values()) {
            map.put(e.getValue(), e);
        }
    }

    private final Byte value;
    @Getter
    private final String desc;

    @JsonCreator
    public static LocalMessageStatusEnum fromValue(Byte value) {
        LocalMessageStatusEnum result = getByValue(value);
        if (result == null) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "不支持的用户状态值: " + value);
        }
        return result;
    }

    public static LocalMessageStatusEnum getByValue(Byte value) {
        return map.get(value);
    }

    @JsonValue
    @Override
    public Byte getValue() {
        return value;
    }

    public boolean checkByValue(Byte value) {
        return Objects.equals(this.getValue(), value);
    }

    public boolean checkByValue(LocalMessageStatusEnum other) {
        return other != null && Objects.equals(this.getValue(), other.getValue());
    }
}
