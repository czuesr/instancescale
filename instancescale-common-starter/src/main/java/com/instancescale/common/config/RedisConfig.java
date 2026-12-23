package com.instancescale.common.config;

import com.alibaba.fastjson2.support.spring6.data.redis.FastJsonRedisSerializer;
import com.instancescale.common.redis.utils.StringRedisUtil;
import com.instancescale.common.redis.serializer.ProtobufRedisSerializer;
import com.instancescale.common.redis.template.ObjectRedisTemplate;
import com.instancescale.common.redis.utils.IntegerRedisUtil;
import com.instancescale.common.redis.utils.LongRedisUtil;
import com.instancescale.common.redis.utils.ObjectRedisUtil;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.JdkSerializationRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;

/**
 * Redis自动配置类。
 * <p>
 * 本类是 instancescale-common-starter 中 Redis 相关功能的核心自动配置，
 * 当 classpath 中存在 {@link StringRedisTemplate} 且配置
 * {@code instancescale.common.redis.enabled=true}（默认开启）时自动生效。
 * </p>
 * <p>主要职责：</p>
 * <ul>
 *   <li>注册 {@link ObjectRedisTemplate}，支持自定义序列化器的泛型 Redis 操作模板</li>
 *   <li>注册各种类型安全的 Redis 工具类（String、Integer、Long、Object）</li>
 *   <li>根据 {@code instancescale.redis.serializer} 配置项选择序列化策略：
 *       jackson（默认）、fastjson、jdk、protobuf 四种</li>
 * </ul>
 *
 * @author InstanceScale
 * @date 2026/3/21  1:16
 * @see ObjectRedisTemplate
 * @see ProtobufRedisSerializer
 */
@AutoConfiguration
@ConditionalOnClass(StringRedisTemplate.class)
@ConditionalOnProperty(prefix = "instancescale.common.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RedisConfig {


    /**
     * 创建自定义的 ObjectRedisTemplate Bean。
     * <p>
     * Key 使用 {@link StringRedisSerializer} 序列化，Value 使用注入的 {@link RedisSerializer} 序列化。
     * 仅在容器中不存在同类型 Bean 时创建。
     * </p>
     *
     * @param connectionFactory Redis 连接工厂，由 Spring 自动注入
     * @param redisSerializer    Value 序列化器，根据配置选择 Jackson/FastJSON/JDK/Protobuf
     * @return 配置好序列化策略的 ObjectRedisTemplate 实例
     */
    @Bean
    @ConditionalOnBean(RedisConnectionFactory.class)
    @ConditionalOnMissingBean(ObjectRedisTemplate.class)
    public ObjectRedisTemplate objectRedisTemplate(RedisConnectionFactory connectionFactory, RedisSerializer redisSerializer) {
        return new ObjectRedisTemplate(connectionFactory, redisSerializer);
    }

    /**
     * 创建整型 Redis 工具类 Bean。
     * <p>封装了 Integer 类型的 set/get/自增/自减等常用操作，自动处理字符串与整型的转换。</p>
     *
     * @param redisTemplate Spring 提供的 StringRedisTemplate
     * @return IntegerRedisUtil 实例
     */
    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean(IntegerRedisUtil.class)
    public IntegerRedisUtil intRedisUtil(StringRedisTemplate redisTemplate) {
        return new IntegerRedisUtil(redisTemplate);
    }

    /**
     * 创建长整型 Redis 工具类 Bean。
     * <p>封装了 Long 类型的 set/get/自增/自减等常用操作，自动处理字符串与长整型的转换。</p>
     *
     * @param redisTemplate Spring 提供的 StringRedisTemplate
     * @return LongRedisUtil 实例
     */
    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean(LongRedisUtil.class)
    public LongRedisUtil longRedisUtil(StringRedisTemplate redisTemplate) {
        return new LongRedisUtil(redisTemplate);
    }

    /**
     * 创建对象 Redis 工具类 Bean。
     * <p>基于 {@link ObjectRedisTemplate}，支持任意 Java 对象的序列化存储。</p>
     *
     * @param objectRedisTemplate 自定义的对象 Redis 模板
     * @return ObjectRedisUtil 实例
     */
    @Bean
    @ConditionalOnBean(ObjectRedisTemplate.class)
    @ConditionalOnMissingBean(ObjectRedisUtil.class)
    public ObjectRedisUtil objectRedisUtil(ObjectRedisTemplate objectRedisTemplate) {
        return new ObjectRedisUtil(objectRedisTemplate);
    }

    /**
     * 创建字符串 Redis 工具类 Bean。
     * <p>封装了 String 类型的 set/get/删除/判断存在/过期等常用操作。</p>
     *
     * @param stringRedisTemplate Spring 提供的 StringRedisTemplate
     * @return StringRedisUtil 实例
     */
    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean(StringRedisUtil.class)
    public StringRedisUtil stringRedisUtil(StringRedisTemplate stringRedisTemplate) {
        return new StringRedisUtil(stringRedisTemplate);
    }

    /**
     * 创建 Jackson JSON 序列化器（默认序列化器）。
     * <p>当配置 {@code instancescale.redis.serializer=jackson} 或未配置时生效。</p>
     *
     * @return JacksonJsonRedisSerializer 实例
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(value = "instancescale.redis.serializer", havingValue = "jackson", matchIfMissing = true)
    public RedisSerializer jacksonRedisSerializer() {
        return new JacksonJsonRedisSerializer<>(Object.class);
    }

    /**
     * 创建 FastJSON 序列化器。
     * <p>当配置 {@code instancescale.redis.serializer=fastjson} 时生效。</p>
     *
     * @return FastJsonRedisSerializer 实例
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(value = "instancescale.redis.serializer", havingValue = "fastjson")
    public RedisSerializer<Object> fastjsonRedisSerializer() {
        return new FastJsonRedisSerializer<>(Object.class);
    }

    /**
     * 创建 JDK 原生序列化器。
     * <p>当配置 {@code instancescale.redis.serializer=jdk} 时生效。性能一般但兼容性最好。</p>
     *
     * @return JdkSerializationRedisSerializer 实例
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(value = "instancescale.redis.serializer", havingValue = "jdk")
    public RedisSerializer jdkSerializationRedisSerializer() {
        return new JdkSerializationRedisSerializer();
    }

    /**
     * 创建 Protobuf 序列化器。
     * <p>当配置 {@code instancescale.redis.serializer=protobuf} 时生效。
     * 要求存储的对象必须实现 {@link com.google.protobuf.Message} 接口，
     * 且类名必须以 {@code com.instancescale.} 开头（白名单安全校验）。</p>
     *
     * @return ProtobufRedisSerializer 实例
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(value = "instancescale.redis.serializer", havingValue = "protobuf")
    public ProtobufRedisSerializer protobufRedisSerializer() {
        return new ProtobufRedisSerializer();
    }
}
