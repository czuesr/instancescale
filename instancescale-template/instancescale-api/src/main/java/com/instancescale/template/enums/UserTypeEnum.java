package com.instancescale.template.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.instancescale.model.inter.BaseByteEnum;
import lombok.Getter;

import java.util.HashMap;
import java.util.Map;

/**
 * 用户类型枚举。
 */
public enum UserTypeEnum implements BaseByteEnum {

    NORMAL((byte) 1, "普通用户"),
    ADMIN((byte) 2, "管理员");

    private static final Map<Byte, UserTypeEnum> MAP = new HashMap<>(2);

    static {
        for (UserTypeEnum e : UserTypeEnum.values()) {
            MAP.put(e.getValue(), e);
        }
    }

    @Getter
    private final Byte value;
    @Getter
    private final String desc;

    UserTypeEnum(Byte value, String desc) {
        this.value = value;
        this.desc = desc;
    }

    @JsonCreator
    public static UserTypeEnum fromValue(Byte value) {
        return MAP.get(value);
    }

    @JsonValue
    @Override
    public Byte getValue() {
        return value;
    }
}
