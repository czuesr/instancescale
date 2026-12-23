package com.instancescale.userlog.consumer;

import com.alibaba.fastjson2.JSON;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.userlog.model.UserActionLog;
import com.instancescale.userlog.mq.body.UserLogMqBody;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;

/**
 * 示例，勿注册为 Bean。
 * ============================================================
 * RocketMQ 用户操作日志消费端示例（非 @Component 样例桩，不写数据库）。
 * 展示如何消费 user-action-log-topic 中的消息；本类不会落库。
 *
 * 消息消费流程：
 * 1. RocketMQ Broker 推送消息到 Consumer
 * 2. handleMessage() 被调用，接收原始 JSON 字符串
 * 3. Jackson 反序列化为 MQMessage<UserLogMqBody> 泛型结构
 * 4. 提取 UserLogMqBody 中的 UserActionLog 日志数据
 * 5. 示例仅打印日志，不写数据库
 *
 * 消息结构（与发送端对应）：
 * MQMessage<UserLogMqBody> → UserLogMqBody → UserActionLog
 *
 * 注意事项：
 * - 消费失败会抛出异常，RocketMQ 会自动重试（默认 16 次）
 * - 消费端需做好幂等处理（通过 messageId 去重）
 * - 示例，勿注册为 Bean；不执行数据库写入
 */
@Slf4j
public class RocketMQUserLogConsumerExample {

    /** Jackson ObjectMapper（注册 JavaTimeModule 以支持 LocalDateTime 序列化） */
    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    /**
     * 处理接收到的 MQ 消息
     *
     * @param messageJson MQ 消息的原始 JSON 字符串
     */
    public void handleMessage(String messageJson) {
        try {
            // 反序列化为带泛型的 MQMessage<UserLogMqBody>
            JavaType type = MAPPER.getTypeFactory().constructParametricType(MQMessage.class, UserLogMqBody.class);
            MQMessage<UserLogMqBody> mq = MAPPER.readValue(messageJson, type);
            UserLogMqBody body = mq.getBody();
            if (body == null || body.getLogData() == null) {
                log.warn("[UserLogConsumer] Empty body, skip");
                return;
            }
            UserActionLog logData = body.getLogData();
            log.info("[UserLogConsumer] Received log: userNo={}, action={}, desc={}",
                    logData.getUserNo(),
                    logData.getActionType(),
                    logData.getActionDesc());
            // 示例桩：不写数据库。业务持久化请在自有 Consumer 中实现，勿将本类注册为 Bean。
        } catch (Exception e) {
            log.error("[UserLogConsumer] Failed to process message: " + e, e);
        }
    }
}