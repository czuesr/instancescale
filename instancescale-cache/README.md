# instancescale-cache

## 项目概述

**instancescale-cache** 是一个面向 Spring Boot 4 的缓存 starter：以 **Redis 为主存储**，在连接异常或健康检查判定不可用时**自动降级到进程内 Caffeine**；支持按业务声明的缓存分区做 **JSON 序列化**（含 `List<T>` 泛型）；可选通过 **RocketMQ 广播**在 Redis 不可用时让其它实例**失效本地 Caffeine**，降低多实例脏读窗口。

配置属性前缀为 **`instancescale.cache`**（与现有 instancescale 体系对齐；Maven 坐标仍为 `io.instancescale:instancescale-cache`）。

## 项目树

```
instancescale-cache/
├── pom.xml
├── README.md
└── src/main/
    ├── java/com/instancescale/cache/
    │   ├── config/
    │   │   ├── CacheAutoConfiguration.java      # Redis 健康检查 Bean、可选 MQ Producer
    │   │   ├── CacheConfigurationProvider.java   # 业务声明缓存名与值类型
    │   │   ├── CacheManagerAutoConfiguration.java # FallbackCacheManager 装配
    │   │   └── CacheProperties.java              # instancescale.cache 配置绑定
    │   ├── core/
    │   │   ├── FallbackCache.java                # 单分区：Redis + Caffeine 组合 Cache
    │   │   ├── FallbackCacheManager.java         # CacheManager：懒建 FallbackCache
    │   │   ├── FallbackCacheManagerBuilder.java  # 构建内层 RedisCacheManager + 外层管理器
    │   │   └── RedisHealthChecker.java           # 定时 ping、标记健康/触发恢复回调
    │   ├── enums/
    │   │   └── CacheEventType.java               # MQ 失效事件类型
    │   ├── serializer/
    │   │   ├── RedisCacheObjectMapperFactory.java
    │   │   ├── RedisTemporalJsonModule.java
    │   │   └── TypedJsonRedisSerializer.java
    │   └── sync/
    │       ├── AbstractCacheInvalidateConsumer.java
    │       ├── CacheInvalidateEvent.java
    │       └── CacheInvalidateProducer.java
    └── resources/META-INF/spring/
        └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

## 依赖

```xml
<dependency>
    <groupId>io.instancescale</groupId>
    <artifactId>instancescale-cache</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>
```

## 配置

配置前缀与 `CacheProperties` 一致（**`instancescale.cache`**）。

```yaml
instancescale:
  cache:
    enabled: true
    redis:
      key-prefix: "app:cache:"
      ttl-seconds: 600
      ttl-random-offset: 100
    caffeine:
      max-size: 10000
      ttl-seconds: 600
    fallback:
      health-check-interval: 10000
      recovery:
        local-cache-delay-seconds: 30
        batch-clear-interval-ms: 100
    mq:
      enabled: false
      topic: cache-invalidate-topic
      consumer-group: cache-invalidate-consumer-group
```

### 配置说明

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `instancescale.cache.enabled` | true | 是否启用缓存 |
| `instancescale.cache.redis.key-prefix` | `instancescale:` | Redis key 前缀 |
| `instancescale.cache.redis.ttl-seconds` | 600 | Redis TTL（秒） |
| `instancescale.cache.redis.ttl-random-offset` | 100 | TTL 随机偏移量，防雪崩 |
| `instancescale.cache.caffeine.max-size` | 10000 | Caffeine 最大容量 |
| `instancescale.cache.caffeine.ttl-seconds` | 600 | Caffeine TTL（秒） |
| `instancescale.cache.fallback.health-check-interval` | 10000 | Redis 健康检查间隔（毫秒） |
| `instancescale.cache.fallback.recovery.local-cache-delay-seconds` | 30 | Redis 恢复后延迟清本地缓存（秒） |
| `instancescale.cache.fallback.recovery.batch-clear-interval-ms` | 100 | 分批清 Redis 间隔（毫秒） |
| `instancescale.cache.mq.enabled` | false | 是否启用 MQ 广播 |
| `instancescale.cache.mq.topic` | cache-invalidate-topic | MQ topic |
| `instancescale.cache.mq.consumer-group` | cache-invalidate-consumer-group | MQ 消费组 |

## 使用

### 1. 声明缓存定义

```java
@Component
public class MyCacheConfigProvider implements CacheConfigurationProvider {

    @Override
    public List<CacheDefinition> getCacheDefinitions() {
        return List.of(
            CacheDefinition.of("user", UserDto.class),
            CacheDefinition.ofList("user:list", UserDto.class)
        );
    }
}
```

`CacheDefinition` 提供以下工厂方法：

- `CacheDefinition.of(cacheName, valueType)` - 单对象值类型分区
- `CacheDefinition.ofList(cacheName, elementType)` - `List<elementType>` 分区
- `CacheDefinition.ofMap(cacheName, mapType, valueType)` - Map 形态分区

### 2. 使用 Spring Cache 注解

```java
@Cacheable(value = "user", key = "#id")
public UserDto getById(Long id) {
    return userMapper.selectById(id);
}

@CacheEvict(value = "user", key = "#id")
public void update(Long id, UserDto dto) {
    userMapper.updateById(dto);
}
```

### 3. MQ 消费者（多实例可选）

```java
@Component
@ConditionalOnBean(CacheInvalidateProducer.class)
@RocketMQMessageListener(
        topic = "${instancescale.cache.mq.topic:cache-invalidate-topic}",
        consumerGroup = "${instancescale.cache.mq.consumer-group:cache-invalidate-consumer-group}",
        messageModel = MessageModel.BROADCASTING
)
public class MyCacheInvalidateConsumer extends AbstractCacheInvalidateConsumer {
    public MyCacheInvalidateConsumer(CacheManager cacheManager, CacheInvalidateProducer producer) {
        super(cacheManager, producer);
    }
}
```

## 工作原理

### 架构概览

- **双层缓存**：Redis 作为主存储，Caffeine 作为本地备用
- **健康检查**：定时检测 Redis 可用性，失败时自动降级
- **恢复机制**：Redis 恢复后渐进清空 Redis，再延迟清空本地 Caffeine
- **MQ 广播**：Redis 不可用时，广播失效消息通知其他实例清本地缓存

### 执行流程

#### 1. 应用启动

1. Spring Boot 加载自动配置，注册 `CacheAutoConfiguration` 和 `CacheManagerAutoConfiguration`
2. 创建 `RedisHealthChecker`，启动定时健康检查
3. 若 MQ 开启，创建 `CacheInvalidateProducer`
4. 构建 `FallbackCacheManager`，包含内层 `RedisCacheManager` 和外层 `FallbackCacheManager`

#### 2. 缓存访问

1. 首次访问某 cache name 时，`FallbackCacheManager` 懒创建 `FallbackCache`
2. `FallbackCache` 优先访问 Redis；若 Redis 不可用或异常，自动切换到 Caffeine
3. 写入时同时写 Caffeine 和 Redis（若可用）
4. 失效时先清本地，再尝试清 Redis；若 Redis 不可用，则广播 MQ 通知其他实例

#### 3. 健康检查与恢复

- 后台定时检测 Redis 连通性
- Redis 从不可用恢复时，触发 `onRedisRecovered`：
  - 渐进式清空各分区 Redis（避免瞬时压力）
  - 延迟后清空所有本地 Caffeine（降低脏读窗口）

## 包结构

```
config/     配置与自动装配
core/       FallbackCache、FallbackCacheManager、RedisHealthChecker
enums/      CacheEventType
serializer/ JSON 序列化与时间模块
sync/       MQ 缓存失效广播
```

## 各文件职责

| 文件 | 职责 |
|------|------|
| `CacheAutoConfiguration` | 注册 `RedisHealthChecker`；在 MQ 开启时注册 `CacheInvalidateProducer` |
| `CacheConfigurationProvider` | 业务实现：返回各 `@Cacheable` 分区名及值类型 |
| `CacheManagerAutoConfiguration` | 装配主 `CacheManager`：`FallbackCacheManagerBuilder` + JSON 序列化 |
| `CacheProperties` | `@ConfigurationProperties("instancescale.cache")`：配置绑定 |
| `FallbackCache` | 实现 Spring `Cache`：读写在 Redis 与 Caffeine 间按健康状态切换 |
| `FallbackCacheManager` | 实现 `CacheManager`：懒创建 `FallbackCache`；Redis 恢复后清理 |
| `FallbackCacheManagerBuilder` | 构建 `RedisCacheManager` + `FallbackCacheManager` |
| `RedisHealthChecker` | 定时 ping Redis；标记健康/触发恢复回调 |
| `CacheEventType` | `EVICT`（按 key）与 `CLEAR`（整分区）枚举 |
| `RedisCacheObjectMapperFactory` | 构建 JSON 序列化用的 ObjectMapper |
| `RedisTemporalJsonModule` | Jackson 模块：时间类型与毫秒时间戳互转 |
| `TypedJsonRedisSerializer` | 按 `JavaType` 或 `List`+元素类型做 JSON 读写 |
| `AbstractCacheInvalidateConsumer` | RocketMQ 监听：解析 `CacheInvalidateEvent`，只清本地层 |
| `CacheInvalidateEvent` | MQ 消息体：事件类型、缓存名、key、实例 ID |
| `CacheInvalidateProducer` | Redis 不健康时向 topic 发送失效/清空消息 |

## 技术栈

- Java 17
- Spring Boot 4.1.4
- Spring Data Redis
- Caffeine
- RocketMQ (可选)
- Jackson 3
- Lombok
