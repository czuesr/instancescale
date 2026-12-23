package com.instancescale.cache.serializer;

import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.*;
import tools.jackson.databind.module.SimpleModule;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import lombok.extern.slf4j.Slf4j;

/**
 * Redis 缓存时间类型 JSON 序列化模块
 *
 * <p>将 Java 8+ 时间类型统一序列化为毫秒级时间戳（long），
 * 解决 Redis 缓存中时间类型序列化/反序列化的兼容性问题。</p>
 *
 * <p>支持的时间类型：</p>
 * <ul>
 *   <li>OffsetDateTime - 带偏移的日期时间</li>
 *   <li>Instant - 时间戳</li>
 *   <li>ZonedDateTime - 带时区的日期时间</li>
 *   <li>LocalDateTime - 本地日期时间（无时区，序列化时使用 UTC）</li>
 *   <li>LocalDate - 本地日期（序列化时使用 UTC 零点）</li>
 *   <li>Date - java.util.Date（传统时间类型）</li>
 * </ul>
 *
 * <p>设计考虑：</p>
 * <ul>
 *   <li>使用毫秒时间戳而非 ISO 字符串，减少存储空间和解析开销</li>
 *   <li>反序列化时兼容数值和字符串两种格式（向后兼容）</li>
 *   <li>提供 fromTree 兜底方法，处理嵌套节点等特殊情况</li>
 *   <li>LocalDateTime/LocalDate 无时区信息，序列化时统一使用 UTC</li>
 * </ul>
 *
 * <p>模块名称：instancescale-redis-cache-temporal</p>
 */
@Slf4j
public class RedisTemporalJsonModule extends SimpleModule {

    /** 延迟初始化的兜底 ObjectMapper（用于解析历史非标准格式） */
    private static final ObjectMapperHolder LEGACY = new ObjectMapperHolder();

    /**
     * 构造函数，注册所有时间类型的序列化器和反序列化器
     */
    public RedisTemporalJsonModule() {
        super("instancescale-redis-cache-temporal");
        // OffsetDateTime 序列化/反序列化
        addSerializer(OffsetDateTime.class, new OffsetDateTimeMillisSerializer());
        addDeserializer(OffsetDateTime.class, new OffsetDateTimeMillisDeserializer());
        // Instant 序列化/反序列化
        addSerializer(Instant.class, new InstantMillisSerializer());
        addDeserializer(Instant.class, new InstantMillisDeserializer());
        // ZonedDateTime 序列化/反序列化
        addSerializer(ZonedDateTime.class, new ZonedDateTimeMillisSerializer());
        addDeserializer(ZonedDateTime.class, new ZonedDateTimeMillisDeserializer());
        // LocalDateTime 序列化/反序列化（无时区，默认 UTC）
        addSerializer(LocalDateTime.class, new LocalDateTimeMillisSerializer());
        addDeserializer(LocalDateTime.class, new LocalDateTimeMillisDeserializer());
        // LocalDate 序列化/反序列化（无时区，默认 UTC 零点）
        addSerializer(LocalDate.class, new LocalDateMillisSerializer());
        addDeserializer(LocalDate.class, new LocalDateMillisDeserializer());
        // java.util.Date 序列化/反序列化
        addSerializer(Date.class, new UtilDateMillisSerializer());
        addDeserializer(Date.class, new UtilDateMillisDeserializer());
    }

    /**
     * 将 OffsetDateTime 转换为毫秒时间戳
     *
     * @param v OffsetDateTime 值
     * @return 毫秒时间戳
     */
    private static long toMillis(OffsetDateTime v) {
        return v.toInstant().toEpochMilli();
    }

    // ==================== OffsetDateTime 序列化/反序列化 ====================

    /** OffsetDateTime 序列化器：转换为毫秒时间戳 */
    private static final class OffsetDateTimeMillisSerializer extends ValueSerializer<OffsetDateTime> {
        @Override
        public void serialize(OffsetDateTime value, JsonGenerator gen, SerializationContext serializers) throws JacksonException {
            if (value == null) {
                gen.writeNull();
            } else {
                gen.writeNumber(toMillis(value));
            }
        }
    }

    /** OffsetDateTime 反序列化器：支持数值（毫秒）和 ISO 字符串两种格式 */
    private static final class OffsetDateTimeMillisDeserializer extends ValueDeserializer<OffsetDateTime> {
        @Override
        public OffsetDateTime deserialize(JsonParser p, DeserializationContext ctx) throws JacksonException {
            return switch (p.currentToken()) {
                case VALUE_NULL -> null;
                case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT ->
                        // 数值格式：毫秒时间戳 -> OffsetDateTime（UTC）
                        OffsetDateTime.ofInstant(Instant.ofEpochMilli(p.getLongValue()), ZoneOffset.UTC);
                case VALUE_STRING ->
                        // ISO 字符串格式：直接解析
                        OffsetDateTime.parse(p.getText(), DateTimeFormatter.ISO_OFFSET_DATE_TIME);
                default -> fromTree(p, OffsetDateTime.class);
            };
        }
    }

    // ==================== Instant 序列化/反序列化 ====================

    /** Instant 序列化器：转换为毫秒时间戳 */
    private static final class InstantMillisSerializer extends ValueSerializer<Instant> {
        @Override
        public void serialize(Instant value, JsonGenerator gen, SerializationContext serializers) throws JacksonException {
            if (value == null) {
                gen.writeNull();
            } else {
                gen.writeNumber(value.toEpochMilli());
            }
        }
    }

    /** Instant 反序列化器：支持数值和 ISO 字符串两种格式 */
    private static final class InstantMillisDeserializer extends ValueDeserializer<Instant> {
        @Override
        public Instant deserialize(JsonParser p, DeserializationContext ctx) throws JacksonException {
            return switch (p.currentToken()) {
                case VALUE_NULL -> null;
                case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT ->
                        // 数值格式：毫秒时间戳 -> Instant
                        Instant.ofEpochMilli(p.getLongValue());
                case VALUE_STRING ->
                        // ISO 字符串格式：直接解析
                        Instant.parse(p.getText());
                default -> fromTree(p, Instant.class);
            };
        }
    }

    // ==================== ZonedDateTime 序列化/反序列化 ====================

    /** ZonedDateTime 序列化器：先转为 Instant 再取毫秒时间戳 */
    private static final class ZonedDateTimeMillisSerializer extends ValueSerializer<ZonedDateTime> {
        @Override
        public void serialize(ZonedDateTime value, JsonGenerator gen, SerializationContext serializers) throws JacksonException {
            if (value == null) {
                gen.writeNull();
            } else {
                gen.writeNumber(value.toInstant().toEpochMilli());
            }
        }
    }

    /** ZonedDateTime 反序列化器：支持数值和 ISO 字符串两种格式 */
    private static final class ZonedDateTimeMillisDeserializer extends ValueDeserializer<ZonedDateTime> {
        @Override
        public ZonedDateTime deserialize(JsonParser p, DeserializationContext ctx) throws JacksonException {
            return switch (p.currentToken()) {
                case VALUE_NULL -> null;
                case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT ->
                        // 数值格式：毫秒时间戳 -> ZonedDateTime（UTC）
                        ZonedDateTime.ofInstant(Instant.ofEpochMilli(p.getLongValue()), ZoneOffset.UTC);
                case VALUE_STRING ->
                        // ISO 字符串格式：直接解析
                        ZonedDateTime.parse(p.getText(), DateTimeFormatter.ISO_ZONED_DATE_TIME);
                default -> fromTree(p, ZonedDateTime.class);
            };
        }
    }

    // ==================== LocalDateTime 序列化/反序列化 ====================

    /** LocalDateTime 序列化器：转为 UTC 毫秒时间戳（LocalDateTime 无时区信息） */
    private static final class LocalDateTimeMillisSerializer extends ValueSerializer<LocalDateTime> {
        @Override
        public void serialize(LocalDateTime value, JsonGenerator gen, SerializationContext serializers) throws JacksonException {
            if (value == null) {
                gen.writeNull();
            } else {
                // LocalDateTime 无时区信息，假设为 UTC 后转换为毫秒时间戳
                gen.writeNumber(value.atZone(ZoneOffset.UTC).toInstant().toEpochMilli());
            }
        }
    }

    /** LocalDateTime 反序列化器：支持数值和 ISO 字符串两种格式 */
    private static final class LocalDateTimeMillisDeserializer extends ValueDeserializer<LocalDateTime> {
        @Override
        public LocalDateTime deserialize(JsonParser p, DeserializationContext ctx) throws JacksonException {
            return switch (p.currentToken()) {
                case VALUE_NULL -> null;
                case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT ->
                        // 数值格式：毫秒时间戳 -> LocalDateTime（UTC）
                        LocalDateTime.ofInstant(Instant.ofEpochMilli(p.getLongValue()), ZoneOffset.UTC);
                case VALUE_STRING ->
                        // ISO 字符串格式：直接解析
                        LocalDateTime.parse(p.getText(), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                default -> fromTree(p, LocalDateTime.class);
            };
        }
    }

    // ==================== LocalDate 序列化/反序列化 ====================

    /** LocalDate 序列化器：转为 UTC 零点的毫秒时间戳 */
    private static final class LocalDateMillisSerializer extends ValueSerializer<LocalDate> {
        @Override
        public void serialize(LocalDate value, JsonGenerator gen, SerializationContext serializers) throws JacksonException {
            if (value == null) {
                gen.writeNull();
            } else {
                // LocalDate 无时间信息，使用 UTC 零点转换为毫秒时间戳
                gen.writeNumber(value.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());
            }
        }
    }

    /** LocalDate 反序列化器：支持数值和 ISO 字符串两种格式 */
    private static final class LocalDateMillisDeserializer extends ValueDeserializer<LocalDate> {
        @Override
        public LocalDate deserialize(JsonParser p, DeserializationContext ctx) throws JacksonException {
            return switch (p.currentToken()) {
                case VALUE_NULL -> null;
                case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT ->
                        // 数值格式：毫秒时间戳 -> LocalDate（UTC）
                        LocalDate.ofInstant(Instant.ofEpochMilli(p.getLongValue()), ZoneOffset.UTC);
                case VALUE_STRING ->
                        // ISO 字符串格式：直接解析
                        LocalDate.parse(p.getText(), DateTimeFormatter.ISO_LOCAL_DATE);
                default -> fromTree(p, LocalDate.class);
            };
        }
    }

    // ==================== java.util.Date 序列化/反序列化 ====================

    /** java.util.Date 序列化器：直接取毫秒时间戳 */
    private static final class UtilDateMillisSerializer extends ValueSerializer<Date> {
        @Override
        public void serialize(Date value, JsonGenerator gen, SerializationContext serializers) throws JacksonException {
            if (value == null) {
                gen.writeNull();
            } else {
                // Date.getTime() 直接返回毫秒时间戳
                gen.writeNumber(value.getTime());
            }
        }
    }

    /** java.util.Date 反序列化器：仅支持数值格式 */
    private static final class UtilDateMillisDeserializer extends ValueDeserializer<Date> {
        @Override
        public Date deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException {
            return switch (p.currentToken()) {
                case VALUE_NULL -> null;
                case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT ->
                        // 数值格式：毫秒时间戳 -> Date
                        new Date(p.getLongValue());
                default -> fromTree(p, Date.class);
            };
        }
    }

    // ==================== 兜底反序列化 ====================

    /**
     * 兜底反序列化方法
     *
     * <p>当标准 switch 无法处理时（如 JsonNode 嵌套场景），
     * 使用 JsonNode 作为中间层进行类型转换。</p>
     *
     * @param p    JSON 解析器
     * @param type 目标类型
     * @return 反序列化后的对象
     */
    private static <T> T fromTree(JsonParser p, Class<T> type) throws JacksonException {
        JsonNode n = (JsonNode) p.readValueAsTree();

        if (n == null || n.isNull()) {
            return null;
        }

        // 如果是数值节点，根据目标类型分别处理
        if (n.isNumber()) {
            long value = n.longValue();

            if (type == OffsetDateTime.class) {
                return type.cast(OffsetDateTime.ofInstant(Instant.ofEpochMilli(value), ZoneOffset.UTC));
            }

            if (type == Instant.class) {
                return type.cast(Instant.ofEpochMilli(value));
            }

            if (type == ZonedDateTime.class) {
                return type.cast(ZonedDateTime.ofInstant(Instant.ofEpochMilli(value), ZoneOffset.UTC));
            }

            if (type == LocalDateTime.class) {
                return type.cast(LocalDateTime.ofInstant(Instant.ofEpochMilli(value), ZoneOffset.UTC));
            }

            if (type == LocalDate.class) {
                return type.cast(LocalDateTime.ofInstant(Instant.ofEpochMilli(value), ZoneOffset.UTC).toLocalDate());
            }

            if (type == Date.class) {
                return type.cast(new Date(value));
            }
        }

        // 兜底：使用兼容旧格式的 ObjectMapper 转换（支持数组/对象形态等历史格式）
        return LEGACY.convert(n, type);
    }

    /**
     * 延迟持有带 JavaTimeModule 的 ObjectMapper
     *
     * <p>用于解析历史数据中可能出现的非标准格式（如数组形态 [year,month,day] 等）。
     * 使用延迟初始化避免循环依赖。</p>
     */
    private static final class ObjectMapperHolder {
        /** 兼容旧格式的 ObjectMapper，注册了 JavaTimeModule */
        private final tools.jackson.databind.ObjectMapper mapper;

        ObjectMapperHolder() {
            mapper = JsonMapper.builder()
                    .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .build();
        }

        /**
         * 将 JsonNode 转换为目标类型
         *
         * @param n    JsonNode 节点
         * @param type 目标类型
         * @return 转换后的对象
         */
        <T> T convert(JsonNode n, Class<T> type) {
            return mapper.convertValue(n, type);
        }
    }
}
