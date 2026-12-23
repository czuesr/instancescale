package com.instancescale.model.constants;

/**
 * 应用级常量定义接口。
 * <p>
 * 集中管理与应用全局配置相关的常量，如应用名称前缀、服务标识等。
 * 所有常量均为 public static final，可通过接口名直接访问。
 * </p>
 *
 * @author InstanceScale
 * @date 2026/5/23  17:45
 */
public interface AppConstants {

    /**
     * 应用名称前缀，用于构建服务名、线程名、日志前缀等。
     * <p>例如：分布式锁的 key 前缀、Redis key 前缀等。</p>
     */
    String APP_NAME = "instancescale-";
}
