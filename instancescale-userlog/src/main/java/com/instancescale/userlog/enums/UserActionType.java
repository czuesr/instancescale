package com.instancescale.userlog.enums;

/**
 * 用户操作类型枚举
 * ============================================================
 * 定义所有可记录的用户行为类型，每个枚举值包含：
 * - description: 操作的中文描述（用于默认日志描述）
 * - category: 操作分类（用于 MQ 消息的 tag 路由和按分类统计）
 *
 * MQ 消息路由机制：
 * 发送端使用 category 作为 RocketMQ 的 tag，消费者可以按 tag 过滤。
 * 例如：consumer.registerMessageListener(TAG, "account", listener)
 * 只接收 "account" 分类下的操作日志（如登录、注册等账户相关操作）。
 *
 * 扩展方式：
 * 新增操作类型只需添加枚举值，无需修改切面代码。
 * 示例：LOGOUT("登出", "account")、CREATE_ORDER("下单", "order")
 */
public enum UserActionType {
    /** 用户登录操作，归类到 "account"（账户）分类下 */
    LOGIN("登录", "account"),
    /** 更新操作 */
    UPDATE("更新", "account"),
    /** 删除操作 */
    DELETE("删除", "account");

    /** 操作的中文描述，用作 UserActionLog.actionDesc 的默认值 */
    private final String description;

    /**
     * 操作分类标签，用作 RocketMQ 消息的 tag。
     * 同一分类的操作会被路由到相同的 tag，便于消费者按分类过滤。
     */
    private final String category;

    UserActionType(String description, String category) {
        this.description = description;
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public String getCategory() {
        return category;
    }
}
