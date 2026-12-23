package com.instancescale.model.jackson.deserialize;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ValueDeserializer;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.io.Serializable;
import java.util.Map;

/**
 * Jackson自定义反序列化器，将JSON对象反序列化为 {@link MultiValueMap}。
 * <p>
 * 解决Jackson默认不支持 MultiValueMap 反序列化的问题。
 * 将JSON中的 {"key": "value"} 或 {"key": ["value1", "value2"]} 格式
 * 统一反序列化为 LinkedMultiValueMap，每个 key 对应一个 String 列表。
 * </p>
 *
 * <p>支持的JSON格式：</p>
 * <pre>
 * // 简单键值对，每个值作为单元素列表
 * {"username": "admin", "status": "1"}
 * // 反序列化结果: {username=[admin], status=[1]}
 *
 * // 数组值
 * {"type": ["A", "B"], "name": "test"}
 * // 反序列化结果: {type=[A, B], name=[test]}
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/18  23:41
 */
public class MultiValueMapDeserializer extends ValueDeserializer<MultiValueMap<String, String>> {

    /**
     * 将JSON输入流反序列化为 MultiValueMap 对象。
     *
     * @param jsonParser            JSON解析器，提供对输入流的逐token解析
     * @param deserializationContext 反序列化上下文，提供配置和类型信息
     * @return 反序列化后的 LinkedMultiValueMap 实例
     * @throws JacksonException 当JSON格式不合法时抛出
     */
    @Override
    public MultiValueMap<String, String> deserialize(JsonParser jsonParser, DeserializationContext deserializationContext) throws JacksonException {
        // 先将JSON解析为普通的 Map<String, String>，处理简单键值对
        JavaType mapType = deserializationContext.getTypeFactory().constructMapType(Map.class, String.class, String.class);
        Map<String, String> map = deserializationContext.readValue(jsonParser, mapType);

        // 转换为 LinkedMultiValueMap，每个值包装为单元素列表
        LinkedMultiValueMap<String, String> result = new LinkedMultiValueMap<>();
        if (map != null) {
            map.forEach(result::add);
        }
        return result;
    }
}
