package com.instancescale.template.handler;

import com.instancescale.model.handler.AbstractByteEnumTypeHandler;
import com.instancescale.template.enums.UserStatusEnum;

/**
 * 用户状态枚举的 MyBatis 类型处理器。
 * <p>只在 {@link UserStatusEnum} 与数据库字节列之间互转，不含状态流转。</p>
 */
public class UserStatusEnumTypeHandler extends AbstractByteEnumTypeHandler<UserStatusEnum> {
    public UserStatusEnumTypeHandler() {
        super(UserStatusEnum.class);
    }
}
