package com.instancescale.template.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.model.inter.BaseByteEnum;
import com.instancescale.template.errorcode.TemplateErrorCode;
import lombok.Getter;

import java.util.HashMap;
import java.util.Map;

/**
 * 用户状态枚举。
 */
public enum UserStatusEnum implements BaseByteEnum {

    NORMAL((byte) 1, "正常"),
    FROZEN((byte) 2, "冻结"),
    CANCELLED((byte) 3, "注销");

    private static final Map<Byte, UserStatusEnum> MAP = new HashMap<>(3);

    static {
        for (UserStatusEnum e : UserStatusEnum.values()) {
            MAP.put(e.getValue(), e);
        }
    }

    @Getter
    private final Byte value;
    @Getter
    private final String desc;

    UserStatusEnum(Byte value, String desc) {
        this.value = value;
        this.desc = desc;
    }

    @JsonCreator
    public static UserStatusEnum fromValue(Byte value) {
        UserStatusEnum result = MAP.get(value);
        if (result == null) {
            throw new InstanceScaleException(TemplateErrorCode.USER_NOT_EXIST,
                    "不支持的用户状态值: " + value);
        }
        return result;
    }

    @JsonValue
    @Override
    public Byte getValue() {
        return value;
    }
}
