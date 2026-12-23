package com.instancescale.template.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.instancescale.model.inter.BaseByteEnum;
import lombok.Getter;

import java.util.HashMap;
import java.util.Map;

/**
 * 注册渠道枚举。
 */
public enum ChannelEnum implements BaseByteEnum {

    DEVICE((byte) 1, "设备端"),
    PC((byte) 2, "PC端"),
    CLOUD((byte) 3, "云端");

    private static final Map<Byte, ChannelEnum> MAP = new HashMap<>(3);

    static {
        for (ChannelEnum e : ChannelEnum.values()) {
            MAP.put(e.getValue(), e);
        }
    }

    @Getter
    private final Byte value;
    @Getter
    private final String desc;

    ChannelEnum(Byte value, String desc) {
        this.value = value;
        this.desc = desc;
    }

    @JsonCreator
    public static ChannelEnum fromValue(Byte value) {
        return MAP.get(value);
    }

    @JsonValue
    @Override
    public Byte getValue() {
        return value;
    }
}
