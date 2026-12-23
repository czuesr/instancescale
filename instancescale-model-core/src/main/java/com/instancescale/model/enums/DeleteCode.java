package com.instancescale.model.enums;

import lombok.Getter;

/**
 * 逻辑删除状态枚举，用于标识数据的删除状态。
 * <p>
 * 支持逻辑删除（软删除）机制，数据不从数据库物理删除，
 * 而是通过此枚举标记删除状态，便于数据恢复和审计追踪。
 * </p>
 *
 * @author InstanceScale
 * @date 2025/10/4  20:25
 */
@Getter
public enum DeleteCode {

    /** 已删除状态，code = 1 */
    ISDELETE(1, "删除"),

    /** 未删除状态（正常数据），code = 0 */
    NODELETE(0, "未删除");

    /**
     * 删除状态码，0 表示未删除，1 表示已删除。
     */
    private int code;

    /**
     * 构造方法，初始化删除状态码。
     *
     * @param code    状态码数值
     * @param message 状态描述信息
     */
    DeleteCode(int code, String message) {
        this.code = code;
    }

    /**
     * 根据状态码获取对应的枚举实例。
     *
     * @param code 状态码数值（0 或 1）
     * @return 对应的枚举实例，未找到时返回 null
     */
    public static DeleteCode getCode(int code) {
        for (DeleteCode value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return null;
    }
}
