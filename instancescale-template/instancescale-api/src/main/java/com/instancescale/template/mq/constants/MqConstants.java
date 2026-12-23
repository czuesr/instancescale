package com.instancescale.template.mq.constants;

/**
 * RocketMQ 消息常量定义。
 * <p>
 * 统一管理所有 Topic、Tag、Consumer Group 的命名。
 * 命名规范: {业务前缀}-{功能}-{topic/tag/consumer}
 * </p>
 */
public final class MqConstants {

    private MqConstants() {
    }

    public static final String USER_REGISTER_TOPIC = "user-register-topic";
    public static final String REGISTER_TOPIC_NAME = USER_REGISTER_TOPIC;
    public static final String USER_REGISTER_CONSUMER = "user-register-consumer";
    public static final String REGISTER_CONSUMER = USER_REGISTER_CONSUMER;
    public static final String USER_REGISTER_ROLLBACK_CONSUMER = "user-register-rollback-consumer";
    public static final String REGISTER_ROLLBACK_TOPIC_NAME = "user-register-rollback-topic";

    public static final String USER_LOG_TOPIC_NAME = "user-action-log-topic";
    public static final String USER_LOG_CONSUMER = "user-action-log-consumer";

    public static final String ORDER_TOPIC_NAME = "order-create-topic";
    public static final String ORDER_CREATED_TAG = "order-created";
    public static final String ORDER_CREATED_CONSUMER = "order-created-consumer";

    public static final class UserRegisterTag {
        public static final String REGISTER = "user-register";
        public static final String ROLLBACK = "user-register-rollback";
    }
}
