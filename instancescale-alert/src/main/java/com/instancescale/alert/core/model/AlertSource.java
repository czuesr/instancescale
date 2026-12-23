package com.instancescale.alert.core.model;

/**
 * 告警来源枚举。
 *
 * @author InstanceScale
 */
public enum AlertSource {

    /** Prometheus Alertmanager */
    PROMETHEUS,
    /** SkyWalking OAP */
    SKYWALKING,
    /** 应用内部触发 */
    APPLICATION
}
