# Redis 序列化模块使用指南

## 为什么需要序列化？

Redis 自身只存储字节序列（byte[]）。不论 key 还是一个 value 传到 Redis，它都必须变成 byte[] 才能通过网络传输并存入内存。

| Redis 部分 | 序列化原因 |
|-----------|-----------|
| **key** | Java 的 `String` → byte[]，保证查得到、不乱码 |
| **value** | Java 对象 → 可存储的格式（JSON / 二进制），取回时还原 |
| **hashKey** | Hash 结构中的 field 名，同 key 一样需 String → byte[] |
| **hashValue** | Hash 结构中的 field 值，同 value 一样需序列化 |

例如：
```properties
redisTemplate.setKeySerializer(new StringRedisSerializer())      # key "user:123" → byte[]
redisTemplate.setValueSerializer(new Jackson2JsonRedisSerializer(...))  # User对象 → JSON byte[]
redisTemplate.setHashKeySerializer(new StringRedisSerializer())   # hash field → byte[]
redisTemplate.setHashValueSerializer(new Jackson2JsonRedisSerializer(...)) # hash value → byte[]
```

## Redis 的模板体系

```
org.springframework.data.redis.core
  ├── RedisTemplate<K, V>                ← 最底层，需手动配序列化器
  ├── StringRedisTemplate                ← 继承 RedisTemplate<String, String>
  │                                        key + value 全用 StringRedisSerializer
  └── (自己封装的 RedisTemplate 子类)
        ├── LongRedisTemplate             ← RedisTemplate<String, Long>
        │    key: StringRedisSerializer
        │    value: StringRedisSerializer（Long → 字符串存，不丢失精度）
        │
        ├── IntegerRedisTemplate          ← RedisTemplate<String, Integer>
        │    key: StringRedisSerializer
        │    value: StringRedisSerializer（Integer → 字符串存）
        │
        └── ObjectRedisTemplate           ← RedisTemplate<String, Object>
             key: StringRedisSerializer
             value: Jackson/Fastjson/Protobuf（可切换）
```

### StringRedisTemplate（Spring 已内置）

```java
public class StringRedisTemplate extends RedisTemplate<String, String> {
    public StringRedisTemplate() {
        StringRedisSerializer serializer = new StringRedisSerializer();
        setKeySerializer(serializer);
        setValueSerializer(serializer);
        setHashKeySerializer(serializer);
        setHashValueSerializer(serializer);
    }
}
```

所有序列化器全是 `StringRedisSerializer`，key/value 都存字符串。适合简单 KV。

### 为什么要自己封装 LongRedisTemplate / IntegerRedisTemplate？

`StringRedisTemplate` 的 value 是 `String` 类型，存数字时需要手动转换：
```java
stringRedisTemplate.opsForValue().set("count", String.valueOf(100));    // 存
int val = Integer.parseInt(stringRedisTemplate.opsForValue().get("count")); // 取
```

封装 `IntegerRedisTemplate` 后：
```java
integerRedisTemplate.opsForValue().set("count", 100);   // 直接传 int
int val = integerRedisTemplate.opsForValue().get("count"); // 直接返回 int
```

内部自动处理 `Integer ↔ String` 转换，value 在 Redis 中存的就是字符串 `"100"`，人类可读。

### ObjectRedisTemplate

对象类型（POJO、Protobuf Message 等）不能直接转字符串存，需要结构化的序列化格式。`ObjectRedisTemplate` 的 value 序列化器是可切换的——`Jackson2JsonRedisSerializer`、`FastJsonRedisSerializer`、`ProtobufRedisSerializer`，通过配置控制。

## 数据类型 → 序列化器选择

| 数据类型 | 推荐序列化方式 | 原因 |
|---------|--------------|------|
| **String** | `StringRedisSerializer` | 本身就是字符串，直接存，无需转换 |
| **Long / Integer** | `StringRedisSerializer` | 转成字符串 "100" 存，不丢失精度，人类可读，支持 incr/decr |
| **Date / LocalDate / LocalDateTime** | `StringRedisSerializer` | 转成固定格式字符串如 "2026-05-29 19:00:00" |
| **BigDecimal** | `StringRedisSerializer` | 转成字符串避免浮点精度问题 |
| **Boolean** | `StringRedisSerializer` | 存 "true" / "false" |
| **POJO（User / Order 等）** | Jackson / Fastjson / Protobuf | 需要把对象结构序列化为可存储格式 |
| **Protobuf Message** | Protobuf | 体积小、性能高、跨语言 |

## 序列化器详解

### StringRedisSerializer（所有模板的 key 序列化器）

```java
new StringRedisSerializer()
```

- 功能：`String ↔ byte[]` 互转，使用 UTF-8 编码
- 用在：所有模板的 key、hashKey，以及 String/Long/Integer 模板的 value
- 原因：key 必须是字符串才方便查；Long/Integer 转字符串存最简单可靠

### Jackson2JsonRedisSerializer（对象序列化，默认）

```java
new Jackson2JsonRedisSerializer<>(Object.class)
```

- 功能：Java 对象 ↔ JSON byte[]，使用 Jackson 的 ObjectMapper
- 特点：包含类信息，取回时能正确还原类型
- 配置：`instancescale.redis.serializer=jackson`（默认）

### FastJsonRedisSerializer（对象序列化，备选）

```java
new FastJsonRedisSerializer<>(Object.class)
```

- 功能：Java 对象 ↔ JSON byte[]，使用 fastjson2
- 特点：性能略优于 Jackson
- 配置：`instancescale.redis.serializer=fastjson`

### ProtobufRedisSerializer（对象序列化，高性能）

```java
new ProtobufRedisSerializer()
```

- 功能：Protobuf Message ↔ 二进制 byte[]
- 特点：体积最小、性能最高、跨语言
- 限制：只接受 `com.google.protobuf.Message` 的子类
- 配置：`instancescale.redis.serializer=protobuf`

存储格式：`[4字节类名长度][类名UTF8字节][protobuf二进制字节]`

### JdkSerializationRedisSerializer（兼容旧系统）

- 功能：Java 对象 ↔ JDK 序列化 byte[]（实现 `Serializable`）
- 特点：不用额外依赖，但体积大、跨语言差

## 项目中的模板和工具类

### 模板

| 模板类 | key 序列化器 | value 序列化器 | 用途 |
|-------|------------|---------------|------|
| `StringRedisTemplate`（内置） | StringRedisSerializer | StringRedisSerializer | 纯字符串 |
| `LongRedisTemplate` | StringRedisSerializer | StringRedisSerializer | Long 类型（存为字符串） |
| `IntegerRedisTemplate` | StringRedisSerializer | StringRedisSerializer | Integer 类型（存为字符串） |
| `ObjectRedisTemplate` | StringRedisSerializer | 可切换（Jackson/Fastjson/Protobuf） | 任意对象 |

所有模板的 **hashKey/hashValue** 序列化器与 **key/value** 保持一致。

### 工具类

| 工具类 | 底层模板 | 适用数据类型 | 核心方法 |
|-------|---------|------------|---------|
| `StringRedisUtil` | StringRedisTemplate | String | set / get |
| `LongRedisUtil` | StringRedisTemplate | Long | set / get / increment / decrement |
| `IntegerRedisUtil` | StringRedisTemplate | Integer | set / get / increment / decrement |
| `ObjectRedisUtil` | ObjectRedisTemplate | 任意 POJO / Proto | set / get / delete / hasKey / expire |

## 使用方式

### 引入依赖

```xml
<dependency>
    <groupId>io.instancescale</groupId>
    <artifactId>instancescale-common</artifactId>
    <version>${project.version}</version>
</dependency>
```

Spring Boot 自动装配 `RedisConfig`，直接 `@Autowired` 使用，无需额外配置。

### 配置

```properties
# 序列化器切换（默认 jackson）
instancescale.redis.serializer=jackson|fastjson|jdk|protobuf

# Redis 连接
spring.data.redis.host=localhost
spring.data.redis.port=6379
spring.data.redis.password=
```

### String / Long / Integer（用 StringRedisSerializer，即用即取）

```java
@Autowired private StringRedisUtil stringRedisUtil;
@Autowired private LongRedisUtil longRedisUtil;
@Autowired private IntegerRedisUtil integerRedisUtil;

// String
stringRedisUtil.set("name", "张三");
String name = stringRedisUtil.get("name");

// Long
longRedisUtil.set("visits", 1000L);
long val = longRedisUtil.get("visits", 0L);    // 默认 0
longRedisUtil.increment("visits");             // 原子自增

// Integer
integerRedisUtil.set("count", 42);
int count = integerRedisUtil.get("count", 0);
integerRedisUtil.decrement("count");           // 原子自减
```

### 对象（jackson / fastjson — 即用即取）

```java
@Autowired private ObjectRedisUtil objectRedisUtil;

User user = new User("张三", 20);
objectRedisUtil.set("user:1", user);           // 自动 JSON → byte[]
User cached = (User) objectRedisUtil.get("user:1");  // 自动 byte[] → JSON → User
```

无需编译，任意 POJO 可用。

### 对象（protobuf — 需先 `mvn compile`）

```java
@Autowired private ObjectRedisUtil objectRedisUtil;

UserProto user = UserProto.newBuilder().setName("张三").setAge(20).build();
objectRedisUtil.set("user:1", user);           // 自动 Protobuf → byte[]
UserProto cached = (UserProto) objectRedisUtil.get("user:1");
```

**使用步骤：**

1. 在你自己模块的 `src/main/java/xxx/persistence/proto/` 目录下编写 `.proto` 文件
2. 在你自己模块的 `pom.xml` 中添加插件和依赖

```xml
<properties>
    <protobuf.version>3.25.0</protobuf.version>
</properties>

<dependencies>
    <dependency>
        <groupId>com.google.protobuf</groupId>
        <artifactId>protobuf-java</artifactId>
        <version>${protobuf.version}</version>
    </dependency>
</dependencies>

<build>
    <extensions>
        <extension>
            <groupId>kr.motd.maven</groupId>
            <artifactId>os-maven-plugin</artifactId>
            <version>1.7.0</version>
        </extension>
    </extensions>
    <plugins>
        <plugin>
            <groupId>org.xolstice.maven.plugins</groupId>
            <artifactId>protobuf-maven-plugin</artifactId>
            <version>0.6.1</version>
            <configuration>
                <protocArtifact>com.google.protobuf:protoc:${protobuf.version}:exe:${os.detected.classifier}</protocArtifact>
                <protoSourceRoot>src/main/java/xxx/persistence/proto</protoSourceRoot>
            </configuration>
            <executions>
                <execution>
                    <phase>generate-sources</phase>
                    <goals><goal>compile</goal></goals>
                </execution>
            </executions>
        </plugin>
    </plugins>
</build>
```

3. 执行 `mvn compile`（protobuf-maven-plugin 在 generate-sources 阶段自动生成 Java 类）
4. 配置 `instancescale.redis.serializer=protobuf`
5. 使用生成的 Message 对象读写

> ⚠️ **每次修改 `.proto` 文件都必须重新 `mvn compile`，否则修改不会生效。** IDE 不会自动编译 .proto 文件。

## 序列化器对比总结

| 序列化器 | value 格式 | 可读性 | 性能 | 跨语言 | 需要编译 | 适用场景 |
|---------|-----------|-------|------|-------|---------|---------|
| StringRedisSerializer | 字符串 | 高 | 高 | 是 | 否 | String / Long / Integer / Date |
| Jackson2JsonRedisSerializer | JSON | 高 | 中 | 是 | 否 | POJO，默认配置 |
| FastJsonRedisSerializer | JSON | 高 | 中 | 是 | 否 | POJO，备选 |
| JdkSerializationRedisSerializer | 二进制 | 差 | 低 | 否 | 否 | 兼容旧系统 |
| ProtobufRedisSerializer | 二进制 | 差 | 高 | 是 | **是** | 高性能、跨语言场景 |

## 编译与测试

```bash
# 编译（含 proto 代码生成）
mvn compile -pl instancescale-template/instancescale-infrastructure -am

# 运行测试
mvn test -pl instancescale-template/instancescale-apiserver -Dtest=SerializationBenchmarkTest
```
