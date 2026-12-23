package com.instancescale.alert.core.model;

/**
 * 告警状态枚举。
 *
 * @author InstanceScale
 */
public enum AlertStatus {

    /** 告警触发中（未恢复） */
    FIRING,
    /** 告警已恢复 */
    RESOLVED
}
