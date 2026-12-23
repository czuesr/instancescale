package com.instancescale.rocketmq.handler;

import com.instancescale.model.handler.AbstractByteEnumTypeHandler;
import com.instancescale.rocketmq.enums.LocalMessageStatusEnum;
import org.apache.ibatis.type.MappedTypes;

/**
 * 本地消息状态枚举 MyBatis TypeHandler
 * <p>
 * 将 LocalMessageStatusEnum（Byte 类型）与数据库整型字段进行映射。
 * 继承 AbstractByteEnumTypeHandler，自动处理枚举值与字节值的转换。
 * </p>
 *
 * <p>数据库映射：
 * <ul>
 *   <li>0 -> PENDING（待发送）</li>
 *   <li>1 -> SENT（已发送）</li>
 *   <li>2 -> COMPLETED（已完成）</li>
 *   <li>3 -> FAILED（发送失败）</li>
 *   <li>4 -> SENDING（发送中）</li>
 * </ul>
 * </p>
 *
 * <p>使用方式：
 * 在 MyBatis 的 Mapper XML 中配置 typeHandler：
 * <pre>
 * &lt;result column="status" property="status" typeHandler="LocalMessageStatusEnumTypeHandler"/&gt;
 * </pre>
 * </p>
 */
public class LocalMessageStatusEnumTypeHandler extends AbstractByteEnumTypeHandler<LocalMessageStatusEnum> {
    public LocalMessageStatusEnumTypeHandler() {
        super(LocalMessageStatusEnum.class);
    }
}
