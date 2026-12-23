package com.instancescale.rocketmq.template.localmessage.core;

import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;

/**
 * 基于 Jackson 的本地消息序列化器
 * <p>
 * 使用 Jackson ObjectMapper 实现消息体的 JSON 序列化/反序列化。
 * 默认注册 JavaTimeModule，支持 OffsetDateTime、LocalDateTime 等时间类型。
 * </p>
 */
@RequiredArgsConstructor
public class JsonLocalMessageSerializer implements LocalMessageSerializer {
    
    private final ObjectMapper objectMapper;
    
    /**
     * 将消息体序列化为 JSON 字符串
     *
     * @param obj 消息体对象
     * @return JSON 字符串
     * @throws Exception 序列化异常
     */
    @Override
    public String serialize(Object obj) throws Exception {
        return objectMapper.writeValueAsString(obj);
    }
    
    /**
     * 将 JSON 字符串反序列化为目标类型
     *
     * @param json        JSON 字符串
     * @param targetClass 目标类型
     * @param <T>         目标类型泛型
     * @return 反序列化后的对象
     * @throws Exception 反序列化异常
     */
    @Override
    public <T> T deserialize(String json, Class<T> targetClass) throws Exception {
        return objectMapper.readValue(json, targetClass);
    }
}
