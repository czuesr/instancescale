package com.instancescale.rocketmq.template.localmessage.core;

/**
 * 本地消息序列化器接口
 * <p>
 * 定义消息体序列化/反序列化的契约。
 * 默认使用 JSON 序列化，业务方可自定义实现（如 Protobuf、Hessian 等）。
 * </p>
 *
 * <p>默认实现：
 * {@link com.instancescale.rocketmq.template.localmessage.core.JsonLocalMessageSerializer}
 * 使用 Jackson ObjectMapper 实现 JSON 序列化/反序列化。
 * </p>
 *
 * <p>使用场景：
 * <ul>
 *   <li>LocalMessageTemplate 保存消息时调用 serialize() 序列化消息体</li>
 *   <li>LocalMessageRelayTask 中继消息时调用 deserialize() 反序列化消息体</li>
 * </ul>
 * </p>
 */
public interface LocalMessageSerializer {

    /**
     * 将消息体对象序列化为字符串
     *
     * @param obj 消息体对象
     * @return 序列化后的字符串
     * @throws Exception 序列化异常
     */
    String serialize(Object obj) throws Exception;

    /**
     * 将字符串反序列化为目标类型对象
     *
     * @param json        JSON 字符串
     * @param targetClass 目标类型
     * @param <T>         目标类型泛型
     * @return 反序列化后的对象
     * @throws Exception 反序列化异常
     */
    <T> T deserialize(String json, Class<T> targetClass) throws Exception;
}
