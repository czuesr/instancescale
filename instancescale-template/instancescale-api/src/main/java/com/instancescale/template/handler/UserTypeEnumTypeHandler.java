package com.instancescale.template.handler;

import com.instancescale.model.handler.AbstractByteEnumTypeHandler;
import com.instancescale.template.enums.UserTypeEnum;

/**
 * 用户类型枚举的 MyBatis 类型处理器。
 * <p>只在 {@link UserTypeEnum} 与数据库字节列之间互转，不含类型业务判断。</p>
 */
public class UserTypeEnumTypeHandler extends AbstractByteEnumTypeHandler<UserTypeEnum> {
    public UserTypeEnumTypeHandler() {
        super(UserTypeEnum.class);
    }
}
