# InstanceScale 框架学习指南

> 本文不是框架说明书，而是一份从根源出发的框架解剖手册。读完后，你将理解：一个企业级 Java 框架是如何从零搭建的，每个模块解决什么问题，Spring Boot 自动装配是如何串联一切的，以及如何基于此框架快速开发。

---

## 目录

1. [框架全景：从一个需求说起](#1-框架全景从一个需求说起)
2. [第一层基石：instancescale-model — 统一契约](#2-instancescale-model--统一契约)
3. [第二层基石：instancescale-common — 通用能力底座](#3-instancescale-common--通用能力底座)
4. [Spring Boot 自动装配：框架的"心脏"](#4-spring-boot-自动装配框架的心脏)
5. [分布式锁：instancescale-lock — 并发控制](#5-instancescale-lock--并发控制)
6. [缓存框架：instancescale-cache — 二级缓存与降级](#6-instancescale-cache--二级缓存与降级)
7. [消息队列：instancescale-rocketmq — 可靠消息](#7-instancescale-rocketmq--可靠消息)
8. [操作日志：instancescale-userlog — AOP 实战](#8-instancescale-userlog--aop-实战)
9. [Feign 增强：instancescale-feign — 远程调用容错](#9-instancescale-feign--远程调用容错)
10. [其他模块速览](#10-其他模块速览)
11. [Template 实战：从请求到响应的完整链路](#11-template-实战从请求到响应的完整链路)
12. [如何搭建自己的框架](#12-如何搭建自己的框架)
13. [附录：核心文件索引](#13-附录核心文件索引)

---

## 1. 框架全景：从一个需求说起

假设你要为公司搭建一个微服务脚手架，业务团队提了这些需求：

- API 返回格式必须统一（code / message / data）
- 每个接口要知道"谁在调"（用户上下文）
- 分布式环境下要防止并发重复提交
- 数据库操作要自动填充创建人 / 修改时间
- 缓存要能在 Redis 挂掉时自动降级到本地
- MQ 消息要保证最终一致性，不丢不重
- 操作日志要异步记录，不影响主业务
- Feign 远程调用要有熔断降级

**InstanceScale 框架就是对这些需求的系统性回答。** 每个需求对应一个模块，每个模块通过 Spring Boot 自动装配"零配置"生效。

### 1.1 模块依赖关系

```
用户项目 (instancescale-template)
  |
  +-- instancescale-model ---------- 统一响应、错误码、PO 基类
  +-- instancescale-common --------- 上下文管理、拦截器、异常处理、自动填充
  +-- instancescale-lock ----------- 分布式锁、防重复提交
  +-- instancescale-cache ---------- 二级缓存、Redis 降级
  +-- instancescale-rocketmq ------- 本地消息表、可靠消息
  +-- instancescale-userlog -------- 操作日志（AOP）
  +-- instancescale-feign ---------- Feign 增强、熔断降级
  +-- instancescale-parameterValid   参数校验
```

### 1.2 技术栈

| 组件 | 版本 |
|------|------|
| JDK | 17 |
| Spring Boot | 4.1.4 |
| Spring Cloud | 2025.1.6 |
| Spring Cloud Alibaba | 2025.1.0.0 |
| MyBatis-Plus | 3.5.19 |
| Redisson | 4.7.0 |
| Lombok | 1.18.46 |

---

## 2. instancescale-model -- 统一契约

**解决的问题**：所有 API 返回格式不一致，前端需要适配各种响应结构。

### 2.1 ApiResult -- 统一响应包装器

**文件**: `instancescale-model-core/src/main/java/com/instancescale/model/api/response/ApiResult.java`

```java
public class ApiResult<T> {
    private String code;      // 业务状态码
    private String message;   // 提示信息
    private T data;           // 业务数据

    // 静态工厂方法 -- 统一构造入口
    public static <T> ApiResult<T> success(T data) {
        ApiResult<T> result = new ApiResult<>();
        result.setCode(BaseErrorCode.OK.getErrorCode());
        result.setMessage(BaseErrorCode.OK.getErrorMsg());
        result.setData(data);
        return result;
    }

    public static <T> ApiResult<T> error(ErrorCode errorCode, String errorMsg) {
        ApiResult<T> result = new ApiResult<>();
        result.setCode(errorCode.getErrorCode());
        result.setMessage(errorMsg);
        return result;
    }
}
```

**设计模式**：静态工厂方法。所有响应通过 `ApiResult.success()` / `ApiResult.error()` 构造，调用方无法随意篡改 code / message。

### 2.2 ErrorCode -- 错误码契约

**文件**: `instancescale-model-core/src/main/java/com/instancescale/model/errorcode/ErrorCode.java`

```java
public interface ErrorCode {
    String getErrorCode();   // 错误码（如 "SERVICE_ERROR"）
    String getErrorMsg();    // 默认错误信息
}
```

**设计思路**：接口定义契约，每个模块或业务线各自实现自己的错误码枚举。框架核心提供了 `BaseErrorCode`（14 个系统级错误码），业务项目实现 `TemplateErrorCode` 等。

```java
// 框架内置（instancescale-model-core/.../BaseErrorCode.java）
public enum BaseErrorCode implements ErrorCode {
    OK("OK", "成功"),
    SERVICE_ERROR("SERVICE_ERROR", "服务异常"),
    INVALID_PARAMETER("INVALID_PARAMETER", "参数不合法"),
    LOCK_FAILED("LOCK_FAILED", "获取锁失败"),
    PREVENT_DUPLICATION("PREVENT_DUPLICATION", "请勿重复提交"),
    USER_NOT_LOGIN("USER_NOT_LOGIN", "用户未登录"),
    // ... 共 14 个
}

// 业务项目自定义（instancescale-template/.../TemplateErrorCode.java）
public enum TemplateErrorCode implements ErrorCode {
    USER_NOT_EXIST("USER_NOT_EXIST", "用户不存在"),
    USER_ALREADY_EXIST("USER_ALREADY_EXIST", "用户已存在");
}
```

### 2.3 InstanceScaleException -- 统一业务异常

**文件**: `instancescale-model-core/src/main/java/com/instancescale/model/exception/InstanceScaleException.java`

```java
public class InstanceScaleException extends RuntimeException {
    private final String errorCode;

    public InstanceScaleException(ErrorCode errorCode, String errorMsg) {
        super(errorMsg);
        this.errorCode = errorCode.getErrorCode();
    }
}
```

**关键设计**：携带 `errorCode` 字段。`GlobalExceptionHandler` 捕获此异常后，将 errorCode 和 message 一起返回给前端，前端可根据 errorCode 做国际化或特定处理。

### 2.4 BasePo -- 持久化基类

**文件**: `instancescale-model-mybatis/src/main/java/com/instancescale/model/po/impl/BasePo.java`

```java
@Data
@SuperBuilder
public class BasePo implements IPo {
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    protected Long id;                          // 雪花算法主键

    @TableField(fill = FieldFill.INSERT)
    protected String createUserNo;              // 自动填充
    @TableField(fill = FieldFill.INSERT)
    protected OffsetDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    protected String modifyUserNo;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    protected OffsetDateTime modifyTime;

    @Version
    protected Long version;                     // 乐观锁

    @TableLogic(value = "false", delval = "true")
    protected Boolean deleted;                  // 逻辑删除
}
```

**核心思想**：把所有表都有的审计字段（创建人、修改时间、乐观锁、逻辑删除）抽到基类，业务 PO 只关心业务字段。`@TableField(fill=...)` 配合 MyBatis-Plus 的 `MetaObjectHandler` 实现自动填充。

### 2.5 分页模型

**文件**: `instancescale-model-core/src/main/java/com/instancescale/model/api/response/PageResponse.java`

```java
public class PageResponse<T> {
    private Integer currentPage;
    private Integer pageSize;
    private Long totalSize;
    private Integer totalPages;
    private List<T> result;  // 默认空列表，null-safe
}
```

---

## 3. instancescale-common -- 通用能力底座

**解决的问题**：每个 Web 项目都需要"获取当前用户"、"全局异常处理"、"审计字段自动填充"，把这些抽成通用能力。

### 3.1 用户上下文：ThreadLocal 模式

**文件**: `instancescale-common-core/src/main/java/com/instancescale/common/context/UserContext.java`

```java
public class UserContext {
    // 关键：InheritableThreadLocal -- 子线程也能继承父线程的上下文
    private static final InheritableThreadLocal<UserContext> THREAD_LOCAL = new InheritableThreadLocal<>();

    private String userNo;
    private String nickname;
    private String phone;
    private String email;
    private String tokenId;
    private Set<String> permissions;

    public static UserContext get()       { return THREAD_LOCAL.get(); }
    public static void set(UserContext c) { THREAD_LOCAL.set(c); }
    public static void cleanUp()          { THREAD_LOCAL.remove(); }
}
```

**为什么用 InheritableThreadLocal？** 普通 `ThreadLocal` 在线程池场景下会复用线程，导致上一个请求的用户信息"泄漏"到下一个请求。`InheritableThreadLocal` 保证子线程能继承，但同样需要在请求结束时 `cleanUp()`。

### 3.2 拦截器：从 HTTP 请求到 ThreadLocal

**文件**: `instancescale-common-core/src/main/java/com/instancescale/common/web/intercepter/UserContextInterceptor.java`

```java
public class UserContextInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, ...) {
        // 1. 从请求头提取用户信息
        String userNo = decodeHeader(request.getHeader("userNo"));
        String nickname = decodeHeader(request.getHeader("userNickname"));

        // 2. 构建 UserContext 并放入 ThreadLocal
        UserContext context = UserContext.builder()
                .userNo(userNo)
                .nickname(nickname)
                .build();
        UserContext.set(context);
        return true;
    }

    @Override
    public void afterCompletion(...) {
        // 3. 请求结束，清理 ThreadLocal（防止内存泄漏）
        UserContext.cleanUp();
    }
}
```

**调用链**：HTTP 请求 -> `UserContextInterceptor.preHandle()` -> `UserContext.set()` -> Controller / Service 通过 `UserContext.get()` 获取当前用户 -> `afterCompletion()` -> `UserContext.cleanUp()`

### 3.3 审计字段自动填充

**文件**: `instancescale-common-starter/src/main/java/com/instancescale/common/handler/DefaultMetaObjectHandler.java`

```java
@Component
public class DefaultMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        // 从 UserContext 获取当前用户，自动填充到 BasePo 的审计字段
        strictInsertFill(metaObject, "createUserNo", String.class, getCurrentUserNo());
        strictInsertFill(metaObject, "createUserNickname", String.class, getCurrentNickname());
        strictInsertFill(metaObject, "createTime", OffsetDateTime.class, OffsetDateTime.now());
        strictInsertFill(metaObject, "modifyTime", OffsetDateTime.class, OffsetDateTime.now());
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        strictUpdateFill(metaObject, "modifyUserNo", String.class, getCurrentUserNo());
        strictUpdateFill(metaObject, "modifyUserNickname", String.class, getCurrentNickname());
        strictUpdateFill(metaObject, "modifyTime", OffsetDateTime.class, OffsetDateTime.now());
    }

    private String getCurrentUserNo() {
        UserContext ctx = UserContext.get();
        return ctx != null ? ctx.getUserNo() : "SYSTEM";
    }
}
```

**串联**：`UserContextInterceptor` 填充 ThreadLocal -> `DefaultMetaObjectHandler` 从 ThreadLocal 读取 -> 自动写入数据库审计字段。整个过程业务代码零侵入。

### 3.4 全局异常处理

**文件**: `instancescale-common-core/src/main/java/com/instancescale/common/exception/GlobalExceptionHandler.java`

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 业务异常 -> 返回 ErrorCode + Message
    @ExceptionHandler(InstanceScaleException.class)
    public ApiResult<VoidResDto> handleInstanceScaleException(InstanceScaleException e) {
        return ApiResult.error(e.getErrorCode(), e.getMessage());
    }

    // 参数校验异常 -> 拼接字段错误信息
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ApiResult<VoidResDto> handleValidationException(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ApiResult.error(BaseErrorCode.INVALID_PARAMETER, msg);
    }

    // 请求体不可读（unwrap cause chain）
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ApiResult<VoidResDto> handleNotReadable(HttpMessageNotReadableException e) {
        Throwable rootCause = e.getRootCause();
        if (rootCause instanceof InstanceScaleException te) {
            return ApiResult.error(te.getErrorCode(), te.getMessage());
        }
        return ApiResult.error(BaseErrorCode.INVALID_PARAMETER, e.getMessage());
    }

    // 兜底异常
    @ExceptionHandler(Exception.class)
    public ApiResult<VoidResDto> handleException(Exception e) {
        return ApiResult.error(BaseErrorCode.SERVICE_ERROR, "服务异常");
    }
}
```

### 3.5 断言工具

**文件**: `instancescale-common-core/src/main/java/com/instancescale/common/utils/AssertUtil.java`

```java
public class AssertUtil {
    public static void notNull(Object obj, ErrorCode errorCode, String message) {
        if (obj == null) {
            throw new InstanceScaleException(errorCode, message);
        }
    }

    public static void isTrue(boolean condition, ErrorCode errorCode, String message) {
        if (!condition) {
            throw new InstanceScaleException(errorCode, message);
        }
    }

    public static void notBlank(String str, ErrorCode errorCode, String message) {
        if (StringUtils.isBlank(str)) {
            throw new InstanceScaleException(errorCode, message);
        }
    }
}
```

**使用效果**：业务代码中一行代码完成校验 + 异常抛出，比 `if + throw` 简洁得多。

### 3.6 @RequireUserLogin -- 登录校验注解

标注在 Controller 方法上，AOP 切面检查 `UserContext.get()` 是否为 null，为 null 则抛出 `USER_NOT_LOGIN` 异常。

```java
// 使用示例（instancescale-template/.../UserApiController.java:40）
@RequireUserLogin
@GetMapping("/get")
public ApiResult<UserApiResDTO> get(@RequestParam Long id) {
    return ApiResult.success(userApiService.get(id));
}
```

---

## 4. Spring Boot 自动装配：框架的"心脏"

**核心问题**：框架写了这么多类，用户引入 jar 包后怎么就自动生效了？答案是 **Spring Boot Auto-Configuration**。

### 4.1 装配原理（Spring Boot 3/4 模式）

Spring Boot 3 与 4 使用 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 文件（替代旧的 `spring.factories`）注册自动配置类。`EnvironmentPostProcessor` 仍走 `META-INF/spring.factories`。

**流程**：

```
用户项目引入 instancescale-lock.jar
    |
Spring Boot 启动时扫描所有 jar 包的
META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
    |
找到: com.instancescale.lock.config.DistributedLockConfig
    |
加载该配置类（带 @AutoConfiguration 注解）
    |
配置类中的 @Bean + @ConditionalOnXxx 生效
    |
DistributedLockAspect、PreventDuplicationAspect 注册为 Spring Bean
    |
@DistributedLock、@PreventDuplication 注解自动生效
```

### 4.2 实例：instancescale-lock 的自动装配

**注册文件**: `instancescale-lock/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`

```
com.instancescale.lock.config.DistributedLockConfig
```

**配置类**: `instancescale-lock/src/main/java/com/instancescale/lock/config/DistributedLockConfig.java`

```java
@AutoConfiguration
@ConditionalOnClass(RedissonClient.class)
@EnableConfigurationProperties(RedisKeyPrefixProperties.class)
public class DistributedLockConfig {

    // RedissonClient 存在时默认注册；前缀来自 instancescale.lock.*，兼容旧键
    @Bean
    @ConditionalOnBean(RedissonClient.class)
    public DistributedLockAspect distributedLockAspect(RedissonClient redissonClient) {
        return new DistributedLockAspect(resolvePrefix(...), redissonClient);
    }
}
```

### 4.3 关键注解解读

| 注解 | 作用 |
|------|------|
| `@AutoConfiguration` | 标记这是一个自动配置类（Spring Boot 3 起使用） |
| `@EnableConfigurationProperties` | 启用属性配置绑定 |
| `@ConditionalOnProperty` | 只有在 application.yml 中配置了对应属性才生效 |
| `@ConditionalOnClass` | classpath 中存在指定类才生效（如 WebMvcConfigurer） |
| `@ConditionalOnMissingBean` | 允许用户覆盖默认 Bean（用户定义同名 Bean 则框架不创建） |

### 4.4 各模块自动配置清单

| 模块 | AutoConfiguration.imports 内容 | 关键条件 |
|------|------|------|
| instancescale-common-core | ContextConfig, GlobalExceptionHandleConfig, ReactorAutoConfiguration | @ConditionalOnClass(WebMvcConfigurer) |
| instancescale-common-starter | Redis 工具、白名单扫描 | @ConditionalOnClass(RedissonClient) |
| instancescale-lock | DistributedLockConfig | @ConditionalOnProperty |
| instancescale-cache | CacheAutoConfiguration, CacheManagerAutoConfiguration | @ConditionalOnProperty(instancescale.cache.enabled) |
| instancescale-rocketmq | 5 个配置类（Properties, Producer, Consumer, Idempotent, LocalMessage） | @ConditionalOnProperty(instancescale.rocketmq.enabled) |
| instancescale-feign | Feign 增强配置 | @ConditionalOnProperty(instancescale.feign.enabled) |
| instancescale-userlog | 日志 AOP + 消费者 | @ConditionalOnProperty(instancescale.userlog.enabled) |
| instancescale-parameterValid | 参数校验 | 自动生效 |
| instancescale-tenant | 多租户 | @ConditionalOnProperty |
| instancescale-datascope | 数据权限 | @ConditionalOnProperty |

### 4.5 如何自己写一个自动配置模块

```java
// 1. 写你的功能类
public class MyFeatureAspect {
    @Around("@annotation(MyFeature)")
    public Object around(ProceedingJoinPoint pjp) { ... }
}

// 2. 写自动配置类
@AutoConfiguration
@ConditionalOnProperty(prefix = "my.feature", name = "enabled",
                       havingValue = "true", matchIfMissing = true)
public class MyFeatureAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean  // 允许用户覆盖
    public MyFeatureAspect myFeatureAspect() {
        return new MyFeatureAspect();
    }
}

// 3. 创建注册文件
// src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
// 内容: com.example.config.MyFeatureAutoConfiguration
```

这就是 Spring Boot Starter 的标准写法。InstanceScale 框架的每个模块都遵循这个模式。

### 4.6 @ConditionalOnMissingBean 的妙用

```java
@Bean
@ConditionalOnMissingBean
public GlobalExceptionHandler globalExceptionHandler() {
    return new GlobalExceptionHandler();
}
```

这意味着：如果用户项目中自己定义了 `GlobalExceptionHandler`，框架的默认版本就不会创建。**用户可以覆盖框架的任何默认行为。**

---

## 5. instancescale-lock -- 并发控制

**解决的问题**：分布式环境下，多个服务实例同时操作同一资源导致数据不一致。

### 5.1 @DistributedLock -- 分布式互斥锁

**注解文件**: `instancescale-lock/src/main/java/com/instancescale/lock/annotation/DistributedLock.java`

```java
@Target({METHOD, TYPE})
@Retention(RUNTIME)
public @interface DistributedLock {
    String key() default "";       // SpEL 表达式，动态生成锁 Key
    long waitTime() default 0L;    // 最大等待时间（秒），0=不等待直接失败
}
```

**AOP 切面** (`instancescale-lock/src/main/java/com/instancescale/lock/aspect/DistributedLockAspect.java`):

```java
@Aspect
@Order(10)
public class DistributedLockAspect {

    private final String prefix;
    private final RedissonClient redissonClient;

    @Around("@annotation(distributedLock)")
    public Object doAround(ProceedingJoinPoint pjp, DistributedLock distributedLock) {
        // 1. 通过 SpEL 解析 key 表达式，生成锁 Key
        String lockKey = getLockKey(pjp, distributedLock.key());

        // 2. 从 Redisson 获取分布式锁
        RLock lock = redissonClient.getLock(lockKey);

        // 3. 尝试加锁
        boolean locked = lock.tryLock(distributedLock.waitTime(), TimeUnit.SECONDS);
        if (!locked) {
            throw new InstanceScaleException(BaseErrorCode.LOCK_FAILED);
        }

        try {
            // 4. 执行业务方法
            return pjp.proceed();
        } finally {
            // 5. 释放锁
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private String getLockKey(ProceedingJoinPoint pjp, String spelExpression) {
        // Key 格式: prefix + ClassName:methodName + "::" + SpEL计算结果
        // 例如: "lock:UserApiController:register::phone:13800138000"
        String className = pjp.getTarget().getClass().getSimpleName();
        String methodName = ((MethodSignature) pjp.getSignature()).getMethod().getName();
        Object value = new CustomerEvaluator().getValue(spelExpression, pjp);
        return prefix + className + ":" + methodName + "::" + value;
    }
}
```

**关键点**：
- **SpEL 动态 Key**：`key = "#req.phone"` 会从方法参数 `req` 的 `phone` 字段提取值，生成唯一锁 Key
- **Redisson 实现**：底层使用 Redis SETNX，支持可重入锁、看门狗自动续期
- **非 Spring 管理的 Bean**：通过构造器注入，避免代理问题

### 5.2 @PreventDuplication -- 防重复提交

**注解文件**: `instancescale-lock/src/main/java/com/instancescale/lock/annotation/PreventDuplication.java`

```java
@Target(METHOD)
@Retention(RUNTIME)
public @interface PreventDuplication {
    String value() default "";          // SpEL 锁 Key
    long expireSeconds() default 30;    // 锁过期时间（秒）
    long waitTimeMillis() default 0;    // 等待时间（毫秒），0=立即失败
    String message() default "操作过于频繁，请稍后再试";
}
```

**与 @DistributedLock 的区别**：

| 特性 | @DistributedLock | @PreventDuplication |
|------|-----------------|---------------------|
| 用途 | 保护共享资源 | 防止表单重复提交 |
| 等待时间 | 可配置等待 | 默认不等待（立即失败） |
| 过期时间 | 看门狗自动续期 | 固定过期 |
| 异常码 | LOCK_FAILED | PREVENT_DUPLICATION |

### 5.3 Template 中的使用

```java
// 防重复提交（instancescale-template/.../UserApiServiceImpl.java:33）
@Override
@PreventDuplication(value = "#req.phone", timeout = 30)
@Transactional(rollbackFor = Exception.class)
public void register(UserApiRegisterDTO req) { ... }

// 分布式锁（instancescale-template/.../UserApiServiceImpl.java:61）
@Override
@DistributedLock(key = "#req.id", waitTime = 5)
public void update(UserApiReqDTO req) { ... }

// 订单防重复（instancescale-template/.../OrderApiServiceImpl.java:72）
@Override
@PreventDuplication(
        value = "'order:' + #req.productId",
        expireSeconds = 30,
        message = "订单正在创建中，请勿重复提交"
)
@Transactional(rollbackFor = Exception.class)
public Long create(OrderCreateDTO req) { ... }
```

---

## 6. instancescale-cache -- 二级缓存与降级

**解决的问题**：Redis 挂了怎么办？缓存穿透怎么办？

### 6.1 核心设计：Caffeine + Redis 二级缓存

**文件**: `instancescale-cache/src/main/java/com/instancescale/cache/core/FallbackCacheManager.java`

```
请求 -> FallbackCacheManager.getCache(name)
         |
    FallbackCache
    +-- L1: Caffeine (本地内存, 毫秒级)
    |     +-- 未命中 |
    +-- L2: Redis (远程, 毫秒~秒级)
    |     +-- 未命中 |
    +-- 加载器 (数据库查询)

    Redis 挂掉时:
    +-- 自动切换到 Caffeine-only 模式
    +-- 标记 RedisHealthChecker 为 DOWN
    +-- Redis 恢复后自动重建 Redis 缓存
```

**关键代码**（FallbackCacheManager 核心逻辑）：

```java
public class FallbackCacheManager implements CacheManager {
    private final RedisCacheManager redisCacheManager;
    private final RedisHealthChecker redisHealthChecker;
    private final Map<String, FallbackCache> cacheMap = new ConcurrentHashMap<>();

    // Redis 恢复时的回调
    private void onRedisRecovered() {
        // 1. 逐个清空本地缓存（避免瞬间压力打到 Redis）
        clearRedisCachesGradually();
        // 2. 延迟后清空所有本地缓存
        scheduler.schedule(this::clearAllLocalCachesOnly, recoveryDelay);
    }
}
```

### 6.2 使用方式

**定义缓存**（实现 CacheConfigurationProvider 接口）：

```java
// instancescale-template/.../UserCacheConfigProvider.java
@Configuration
public class UserCacheConfigProvider implements CacheConfigurationProvider {
    @Override
    public List<CacheDefinition> getCacheDefinitions() {
        return List.of(
            CacheDefinition.of("USER_BY_ID", UserApiResDTO.class),
            CacheDefinition.of("USER_BY_PHONE", UserApiResDTO.class)
        );
    }
}
```

**读写缓存**：

```java
// 读：缓存未命中时自动查库
UserApiResDTO user = cacheManager.get("USER_BY_ID", "user:" + id, () -> {
    return userDomainService.forceGet(id);
});

// 写：更新后清除缓存
cacheManager.evict("USER_BY_ID", "user:" + id);
```

### 6.3 配置参考

```yaml
instancescale:
  cache:
    enabled: true
```

---

## 7. instancescale-rocketmq -- 可靠消息

**解决的问题**：数据库操作和消息发送如何保证原子性？消息丢失了怎么办？

### 7.1 本地消息表模式

**文件**: `instancescale-rocketmq/src/main/java/com/instancescale/rocketmq/template/localmessage/core/LocalMessageTemplate.java`

```
                    同一事务
                    +------------------------------+
用户请求 ---> | 1. 保存业务数据到 DB           |
              | 2. 保存消息到 local_message 表  |
              | 3. 提交事务                     |
              +------------------------------+
                         |
              后台线程轮询 local_message 表
              状态=PENDING 的消息
                         |
              发送到 RocketMQ
                         |
              更新状态为 SENT -> COMPLETED
```

**核心代码**：

```java
@Transactional(rollbackFor = Exception.class)
public void sendInTransaction(String messageId, String businessKey,
        String topic, String tag, Object body, Runnable businessAction) {
    try {
        // 1. 保存消息到本地消息表
        LocalMessage message = buildMessage(messageId, businessKey, topic, tag, body);
        localMessageRepository.save(message);

        // 2. 执行本地事务（如保存订单）
        businessAction.run();

        // 3. 标记消息为待发送
        message.setStatus(LocalMessage.Status.PENDING);
    } catch (Exception e) {
        message.setStatus(LocalMessage.Status.FAILED);
        throw new LocalMessageException(e);
    }
}
```

### 7.2 幂等消费

**文件**: `instancescale-rocketmq/src/main/java/com/instancescale/rocketmq/consumer/AbstractMessageConsumer.java`

```java
public abstract class AbstractMessageConsumer<T> implements RocketMQListener<MessageExt> {

    @Override
    public void onMessage(MessageExt message) {
        // 1. 反序列化消息体
        T body = deserialize(message);

        // 2. 幂等检查（基于 Redis 或 DB）
        if (idempotentStrategy != null && idempotentStrategy.isDuplicate(message)) {
            log.warn("消息重复消费，跳过: messageId={}", message.getMsgId());
            return;
        }

        // 3. 调用子类实现的业务逻辑
        MessageHandler.ConsumeResult result = handleMessage(body, new MessageContext(message));

        // 4. 失败重试 / 死信队列
        if (result == MessageHandler.ConsumeResult.FAILURE) {
            handleRetry(message);
        }
    }

    // 子类必须实现
    protected abstract MessageHandler.ConsumeResult handleMessage(T body, MessageContext context);
}
```

### 7.3 Template 中的使用

```java
// 订单服务发送消息（instancescale-template/.../OrderApiServiceImpl.java:93）
localMessageTemplate.sendInTransaction(
        messageId,
        orderNo,
        rocketMQProperties.resolveTopic(ORDER_TOPIC),
        ORDER_TAG,
        buildOrderMessageBody(orderPo),
        () -> {
            // 本地事务：此处已在同一事务中，无需额外操作
            log.info("订单消息本地事务执行完成: orderNo={}", orderNo);
        }
);

// 消费者（instancescale-template/.../UserRegisterConsumer.java）
@RocketMQMessageListener(
    topic = "${instancescale.rocketmq.topic-prefix}user-topic",
    consumerGroup = "${instancescale.rocketmq.consumer-group-suffix}user-register"
)
public class UserRegisterConsumer extends AbstractMessageConsumer<UserRegisterMqBody> {
    @Override
    protected MessageHandler.ConsumeResult handleMessage(UserRegisterMqBody body, MessageContext context) {
        // 业务处理逻辑
        return MessageHandler.ConsumeResult.SUCCESS;
    }
}
```

---

## 8. instancescale-userlog -- AOP 实战

**解决的问题**：操作日志代码散落在每个 Controller，无法统一管理和审计。

### 8.1 注解定义

**文件**: `instancescale-userlog/src/main/java/com/instancescale/userlog/annotation/UserLog.java`

```java
@Target(METHOD)
@Retention(RUNTIME)
public @interface UserLog {
    UserActionType type();           // 操作类型（必填）
    String module() default "";      // 模块名
    String desc() default "";        // 描述（支持 SpEL）
    String businessId() default "";  // 业务ID（SpEL）
    boolean logParams() default true;   // 是否记录入参
    boolean logResult() default false;  // 是否记录返回值
    String condition() default "";      // SpEL 条件表达式
}
```

### 8.2 AOP 切面

**文件**: `instancescale-userlog/src/main/java/com/instancescale/userlog/aspect/UserLogAspect.java`

```java
@Aspect
@Slf4j
public class UserLogAspect {

    @Around("@annotation(userLog)")
    public Object around(ProceedingJoinPoint pjp, UserLog userLog) {
        long startTime = System.currentTimeMillis();
        Object result = null;
        boolean success = true;

        try {
            result = pjp.proceed();
            return result;
        } catch (Exception e) {
            success = false;
            throw e;
        } finally {
            // 1. 检查 SpEL 条件
            if (!checkCondition(userLog.condition(), pjp)) return;

            // 2. 构建日志对象
            UserActionLog logEntry = buildLog(pjp, userLog, result, success, startTime);

            // 3. 异步发送到 MQ（不阻塞主业务）
            userLogSender.send(logEntry);
        }
    }

    private UserActionLog buildLog(ProceedingJoinPoint pjp, UserLog userLog, ...) {
        UserActionLog logEntry = new UserActionLog();
        logEntry.setLogId(UUID.randomUUID().toString());
        logEntry.setActionType(userLog.type());
        logEntry.setModule(userLog.module());

        // SpEL 解析动态值
        logEntry.setDesc(evaluator.evaluate(userLog.desc(), pjp));
        logEntry.setBusinessId(evaluator.evaluate(userLog.businessId(), pjp));

        // 记录请求信息
        fillRequestInfo(logEntry);  // URL, Method, ClientIP, UserAgent
        fillTraceId(logEntry);      // SkyWalking TraceId
        applyUserContext(logEntry); // 从 UserContext 获取当前用户

        return logEntry;
    }
}
```

**关键点**：
- **SpEL 动态值**：`desc = "修改用户"` 可以写成 `desc = "#req.phone + ' 修改了个人信息'"`，运行时动态计算
- **异步写入**：通过 MQ 异步发送日志，避免影响主业务响应时间
- **条件记录**：`condition = "#result != null"` 只在返回值非空时记录

### 8.3 Template 中的使用

```java
// Controller 层标注（instancescale-template/.../UserApiController.java:50）
@PostMapping("/update")
@ParameterValidation
@UserLog(type = UserActionType.UPDATE, module = "用户管理", desc = "修改用户信息")
public ApiResult<VoidResDto> update(@RequestBody UserApiReqDTO req) {
    userApiService.update(req);
    return ApiResult.success(VoidResDto.VOID);
}

// Service 层也可以标注（instancescale-template/.../UserApiServiceImpl.java:62）
@DistributedLock(key = "#req.id", waitTime = 5)
@UserLog(type = UserActionType.UPDATE, module = "用户管理", desc = "修改用户信息")
@Transactional(rollbackFor = Exception.class)
public void update(UserApiReqDTO req) { ... }
```

---

## 9. instancescale-feign -- 远程调用容错

**解决的问题**：Feign 调用远程服务失败时，如何降级？如何重试？如何统计？

### 9.1 熔断降级

**文件**: `instancescale-feign/src/main/java/com/instancescale/feign/fallback/AbstractFallbackFactory.java`

```java
public abstract class AbstractFallbackFactory<T> implements FallbackFactory<T> {

    @Override
    public T create(Throwable cause) {
        // 记录降级日志
        log.warn("Feign 调用降级: service={}, cause={}", getServiceName(), cause.getMessage());

        // 调用子类实现的降级逻辑
        return createFallbackInstance(cause);
    }

    protected abstract String getServiceName();
    protected abstract T createFallbackInstance(Throwable cause);
}
```

**在 Template 中的使用**：

```java
// instancescale-template/.../UserFeignClientFallbackFactory.java
@Component
public class UserFeignClientFallbackFactory extends AbstractFallbackFactory<UserFeignClient> {
    @Override
    protected String getServiceName() { return "instancescale-template"; }

    @Override
    protected UserFeignClient createFallbackInstance(Throwable cause) {
        return () -> ApiResult.error("用户服务暂时不可用，请稍后重试");
    }
}

// instancescale-template/.../UserFeignClient.java
@FeignClient(name = "target-service", contextId = "UserFeignClient",
             path = "/feign/user", fallbackFactory = UserFeignClientFallbackFactory.class)
public interface UserFeignClient {
    @GetMapping("/list")
    ApiResult<List<UserFeignResDTO>> list();
}
```

### 9.2 Resilience4j 集成

instancescale-feign 内部集成了 Resilience4j 的 CircuitBreaker、Retry、RateLimiter，通过配置文件控制：

```yaml
instancescale:
  feign:
    retry:
      enabled: true
      max-attempts: 3
      initial-backoff: 100ms
      multiplier: 2.0
    circuit-breaker:
      enabled: true
      failure-rate-threshold: 50
      wait-duration-in-open-state: 10s
    statistics:
      enabled: true
      slow-call-threshold: 1s
    okhttp:
      enabled: true
      connect-timeout: 5s
      read-timeout: 10s
```

---

## 10. 其他模块速览

| 模块 | 核心能力 | 关键注解/类 |
|------|---------|------------|
| instancescale-parameterValid | JSR 380 参数校验 + 自定义注解 | `@ParameterValidation` |
| instancescale-crypto | RSA/AES/SM2/SM4 加解密 | `DigestUtil`, `AesUtil`, `RsaUtil` |
| instancescale-excel | EasyExcel 导入导出 | `ExcelUtil.export()`, `ExcelUtil.importFile()` |
| instancescale-tenant | 多租户数据隔离 | `@TenantIgnore`, `TenantInterceptor` |
| instancescale-datascope | 数据权限控制 | `@DataScope`, `DataScopeInnerInterceptor` |
| instancescale-retry | 声明式重试 | `@Retryable`, `@Recover` |
| instancescale-job | 定时任务封装 | `@Scheduled` 增强 |
| instancescale-alert | 告警通知 | `AlertSender`, `AlertLevel` |
| instancescale-monitor | 监控指标 | `MetricsCollector`, `PrometheusExporter` |
| instancescale-rate-limiter | 限流 | `@RateLimit`, `RateLimiterAspect` |
| instancescale-trace | 链路追踪 | SkyWalking `@Trace` 集成 |
| instancescale-file-starter | MinIO 文件上传 | `FileService`, `FileUploadResult` |
| instancescale-generatecode | 代码生成器 | `CodeGenerator`, `TemplateEngine` |
| instancescale-mcp-client | MCP 客户端 | `McpClient`, `ToolCallHandler` |
| instancescale-ai-a2a-starter | A2A 协议 | `A2AAgent`, `TaskHandler` |
| instancescale-ai-gateway | AI 网关 | `AiGatewayFilter`, `ModelRouter` |
| instancescale-ai-skill | AI Skill | `SkillRegistry`, `SkillExecutor` |

---

## 11. Template 实战：从请求到响应的完整链路

以用户注册为例，追踪一个完整请求的生命周期。

### 11.1 请求链路

```
HTTP POST /api/user/register
    |
    v
+-- UserContextInterceptor.preHandle() --------------------+
|  解析请求头: userNo, userNickname                         |
|  -> UserContext.set(context)                             |
+----------------------------------------------------------+
    |
    v
+-- UserApiController.register() ---------------------------+
|  @ParameterValidation -> 自动校验 DTO 字段               |
|  调用 userApiService.register(req)                       |
+----------------------------------------------------------+
    |
    v
+-- UserApiServiceImpl.register() --------------------------+
|  @PreventDuplication(value="#req.phone", timeout=30)     |
|  -> Redis SETNX "lock:...:phone:13800138000" 30s         |
|                                                          |
|  userDomainService.existsByPhone(phone)                  |
|  -> UserPoMapper.selectCount()                           |
|                                                          |
|  UserPo.builder()...build()                              |
|  userDomainService.save(userPo)                          |
|  -> UserPoMapper.insert()                                |
|  -> DefaultMetaObjectHandler.insertFill()                |
|    -> UserContext.get() -> 填充 createUserNo 等          |
|                                                          |
|  @Transactional -> 提交事务                              |
|  -> finally: 释放防重复锁                                |
+----------------------------------------------------------+
    |
    v
+-- UserContextInterceptor.afterCompletion() ---------------+
|  UserContext.cleanUp()                                   |
+----------------------------------------------------------+
    |
    v
HTTP Response: {"code":"OK","message":"成功","data":null}
```

### 11.2 框架模块参与清单

| 阶段 | 框架模块 | 具体类 |
|------|---------|--------|
| 请求拦截 | instancescale-common | UserContextInterceptor |
| 参数校验 | instancescale-parameterValid | ParameterValidationAspect |
| 防重复提交 | instancescale-lock | PreventDuplicationAspect |
| 统一响应 | instancescale-model | ApiResult, VoidResDto |
| 业务异常 | instancescale-model | InstanceScaleException, BaseErrorCode |
| 审计填充 | instancescale-common-starter | DefaultMetaObjectHandler |
| 异常处理 | instancescale-common | GlobalExceptionHandler |
| 上下文清理 | instancescale-common | UserContextInterceptor.afterCompletion() |

### 11.3 订单创建：MQ 场景

```
HTTP POST /api/order/create
    |
    v
OrderApiController -> OrderApiServiceImpl.create()
    |
    +-- @PreventDuplication -> 防重复提交
    |
    +-- OrderPo 保存到 DB
    |
    +-- LocalMessageTemplate.sendInTransaction()
        |
        +-- 保存消息到 local_message 表（同一事务）
        |
        +-- 后台线程轮询 -> 发送到 RocketMQ
            |
            v
        OrderConsumer.onMessage()
            +-- 幂等检查
            +-- 业务处理
```

### 11.4 商品导出：Excel 场景

```
GET /api/product/export
    |
    v
ProductApiController.export()
    |
    +-- ProductApiService.export() -> 查询所有商品
    |
    +-- EasyExcel.write(response.getOutputStream(), ProductResDTO.class)
        |
        +-- ProductResDTO 上的 @ExcelProperty 定义列
        |
        +-- 流式写入 Excel 文件 -> 返回给前端
```

### 11.5 Feign 调用：熔断降级场景

```
UserFeignClient.list() -> 远程调用
    |
    +-- 成功: 返回 ApiResult<List<UserFeignResDTO>>
    |
    +-- 失败: -> UserFeignClientFallbackFactory
        |
        +-- 返回降级响应: "用户服务暂时不可用，请稍后重试"
```

### 11.6 分层架构与模块对应

```
instancescale-template
+-- instancescale-api           (API 契约层)
|   +-- api/              接口定义
|   +-- dto/req/          请求 DTO
|   +-- dto/res/          响应 DTO
|   +-- enums/            枚举常量
|   +-- errorcode/        业务错误码
|   +-- feign/            Feign Client 定义
|   +-- mq/               MQ 消息体
|
+-- instancescale-apiserver     (API 服务层 - 启动入口)
|   +-- ApiServer.java    Spring Boot 启动类
|   +-- config/           全局配置类
|   +-- rest/             REST Controller
|
+-- instancescale-bizservice    (业务服务层)
|   +-- service/api/      API 服务实现
|   +-- service/domain/   领域服务
|   +-- converter/        对象转换器
|   +-- consumer/         MQ 消费者
|
+-- instancescale-infrastructure (基础设施层)
    +-- persistence/po/   持久化对象
    +-- persistence/mapper/ MyBatis Mapper
    +-- persistence/dao/  DAO 数据访问
```

### 11.7 各层依赖的框架模块

| 层 | 依赖的框架模块 | 用途 |
|----|--------------|------|
| instancescale-api | instancescale-common, instancescale-model, instancescale-feign | 上下文注解、响应模型、Feign 接口 |
| instancescale-apiserver | instancescale-common, instancescale-cache, instancescale-feign, instancescale-userlog, instancescale-parameterValid | 缓存配置、Feign 增强、日志、参数校验 |
| instancescale-bizservice | instancescale-common, instancescale-rocketmq, instancescale-userlog, instancescale-lock | 上下文、MQ、日志、分布式锁 |
| instancescale-infrastructure | instancescale-model-mybatis | BasePo、Mapper 基类 |

---

## 12. 如何搭建自己的框架

基于 InstanceScale 框架的经验，搭建企业级 Java 框架的核心步骤：

### 12.1 分层设计

```
你的框架
+-- model 层       # 统一响应、错误码、基类（零依赖）
+-- common 层      # 通用能力（ThreadLocal、拦截器、异常处理）
+-- 业务能力层     # 每个功能一个模块（锁、缓存、MQ...）
+-- starter 层     # 自动装配入口
```

### 12.2 每个模块的标准结构

```
instancescale-xxx/
+-- pom.xml
+-- src/main/java/
|   +-- annotation/          # 对外暴露的注解
|   +-- aspect/              # AOP 切面实现
|   +-- config/              # 自动配置类
|   +-- util/                # 内部工具
+-- src/main/resources/
    +-- META-INF/spring/
        +-- org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

### 12.3 关键设计原则

1. **注解驱动**：用户通过 `@Xxx` 注解使用功能，不直接调用框架内部类
2. **AOP 实现**：切面类负责拦截、解析注解、执行增强逻辑
3. **条件装配**：`@ConditionalOnProperty` + `@ConditionalOnMissingBean`，用户可开关、可覆盖
4. **ThreadLocal 传递上下文**：拦截器设置 -> 业务代码读取 -> finally 清理
5. **SpEL 动态化**：注解参数支持 SpEL 表达式，运行时从方法参数提取值
6. **异常统一**：所有业务异常继承同一个基类，全局异常处理器统一转换

### 12.4 开发步骤清单

```
Step 1: 定义 model 层
  - ApiResult<T>       统一响应
  - ErrorCode          错误码接口
  - InstanceScaleException   统一异常
  - BasePo             持久化基类

Step 2: 实现 common 层
  - UserContext        ThreadLocal 上下文
  - UserContextInterceptor  拦截器
  - GlobalExceptionHandler  全局异常处理
  - DefaultMetaObjectHandler  自动填充

Step 3: 实现业务模块（每个模块独立）
  - 编写注解（如 @DistributedLock）
  - 编写 AOP 切面（如 DistributedLockAspect）
  - 编写自动配置类（如 DistributedLockConfig）
  - 创建 AutoConfiguration.imports 注册文件

Step 4: 组装与发布
  - 创建 parent BOM 管理版本
  - 创建 aggregator POM 聚合模块
  - mvn install 发布到本地/远程仓库
```

### 12.5 常见陷阱与解决方案

| 问题 | 原因 | 解决方案 |
|------|------|---------|
| 自动配置不生效 | 忘记创建 imports 文件 | 确保 `META-INF/spring/AutoConfiguration.imports` 存在 |
| Bean 冲突 | 多个模块定义同名 Bean | 使用 `@ConditionalOnMissingBean` |
| ThreadLocal 内存泄漏 | 请求结束未清理 | 在拦截器 `afterCompletion()` 中调用 `cleanUp()` |
| AOP 代理失效 | 内部方法调用 | 确保注解方法是 public，且通过 Spring 代理调用 |
| SpEL 解析失败 | 表达式语法错误 | 使用 `@Around` 获取 `ProceedingJoinPoint` 进行解析 |
| 条件装配不按预期 | 属性未配置 | 检查 `matchIfMissing` 参数，默认 false 需要显式配置 |

---

## 13. 附录：核心文件索引

| 模块 | 核心文件 | 路径 |
|------|---------|------|
| model | ApiResult | `instancescale-model-core/.../api/response/ApiResult.java` |
| model | ErrorCode | `instancescale-model-core/.../errorcode/ErrorCode.java` |
| model | BaseErrorCode | `instancescale-model-core/.../errorcode/BaseErrorCode.java` |
| model | InstanceScaleException | `instancescale-model-core/.../exception/InstanceScaleException.java` |
| model | BasePo | `instancescale-model-mybatis/.../po/impl/BasePo.java` |
| model | PageResponse | `instancescale-model-core/.../api/response/PageResponse.java` |
| model | VoidResDto | `instancescale-model-core/.../api/response/VoidResDto.java` |
| common | UserContext | `instancescale-common-core/.../context/UserContext.java` |
| common | UserContextInterceptor | `instancescale-common-core/.../web/intercepter/UserContextInterceptor.java` |
| common | AdminContextInterceptor | `instancescale-common-core/.../web/intercepter/AdminContextInterceptor.java` |
| common | GlobalExceptionHandler | `instancescale-common-core/.../exception/GlobalExceptionHandler.java` |
| common | AssertUtil | `instancescale-common-core/.../utils/AssertUtil.java` |
| common | DefaultMetaObjectHandler | `instancescale-common-starter/.../handler/DefaultMetaObjectHandler.java` |
| common | ContextConfig | `instancescale-common-core/.../config/ContextConfig.java` |
| common | GlobalExceptionHandleConfig | `instancescale-common-core/.../config/GlobalExceptionHandleConfig.java` |
| lock | @DistributedLock | `instancescale-lock/.../annotation/DistributedLock.java` |
| lock | DistributedLockAspect | `instancescale-lock/.../aspect/DistributedLockAspect.java` |
| lock | @PreventDuplication | `instancescale-lock/.../annotation/PreventDuplication.java` |
| lock | PreventDuplicationAspect | `instancescale-lock/.../aspect/PreventDuplicationAspect.java` |
| lock | DistributedLockConfig | `instancescale-lock/.../config/DistributedLockConfig.java` |
| cache | FallbackCacheManager | `instancescale-cache/.../core/FallbackCacheManager.java` |
| cache | CacheConfigurationProvider | `instancescale-cache/.../config/CacheConfigurationProvider.java` |
| cache | CacheAutoConfiguration | `instancescale-cache/.../config/CacheAutoConfiguration.java` |
| cache | CacheManagerAutoConfiguration | `instancescale-cache/.../config/CacheManagerAutoConfiguration.java` |
| rocketmq | LocalMessageTemplate | `instancescale-rocketmq/.../template/localmessage/core/LocalMessageTemplate.java` |
| rocketmq | AbstractMessageConsumer | `instancescale-rocketmq/.../consumer/AbstractMessageConsumer.java` |
| rocketmq | RocketMQAutoConfiguration | `instancescale-rocketmq/.../config/RocketMQAutoConfiguration.java` |
| userlog | @UserLog | `instancescale-userlog/.../annotation/UserLog.java` |
| userlog | UserLogAspect | `instancescale-userlog/.../aspect/UserLogAspect.java` |
| userlog | UserLogSender | `instancescale-userlog/.../sender/UserLogSender.java` |
| feign | AbstractFallbackFactory | `instancescale-feign/.../fallback/AbstractFallbackFactory.java` |
| feign | FeignResponseInterceptor | `instancescale-feign/.../interceptor/FeignResponseInterceptor.java` |
| parameterValid | @ParameterValidation | `instancescale-parameterValid/.../annotation/ParameterValidation.java` |

### Template 核心文件

| 文件 | 路径 |
|------|------|
| ApiServer (启动类) | `instancescale-template/instancescale-apiserver/.../ApiServer.java` |
| WebMvcConfig | `instancescale-template/instancescale-apiserver/.../config/WebMvcConfig.java` |
| UserCacheConfigProvider | `instancescale-template/instancescale-apiserver/.../config/UserCacheConfigProvider.java` |
| UserApiController | `instancescale-template/instancescale-apiserver/.../rest/api/UserApiController.java` |
| UserApiServiceImpl | `instancescale-template/instancescale-bizservice/.../service/api/api/impl/UserApiServiceImpl.java` |
| OrderApiServiceImpl | `instancescale-template/instancescale-bizservice/.../service/api/order/impl/OrderApiServiceImpl.java` |
| ProductApiController | `instancescale-template/instancescale-apiserver/.../rest/product/ProductApiController.java` |
| ProductApiServiceImpl | `instancescale-template/instancescale-bizservice/.../service/api/product/impl/ProductApiServiceImpl.java` |
| UserFeignClient | `instancescale-template/instancescale-api/.../feign/UserFeignClient.java` |
| UserFeignClientFallbackFactory | `instancescale-template/instancescale-api/.../feign/fallback/UserFeignClientFallbackFactory.java` |
| TemplateErrorCode | `instancescale-template/instancescale-api/.../errorcode/TemplateErrorCode.java` |
| UserPo | `instancescale-template/instancescale-infrastructure/.../persistence/po/UserPo.java` |
| OrderPo | `instancescale-template/instancescale-infrastructure/.../persistence/po/OrderPo.java` |
| ProductPo | `instancescale-template/instancescale-infrastructure/.../persistence/po/ProductPo.java` |

---

> 本指南基于 InstanceScale Framework 1.0-SNAPSHOT，覆盖了核心抽象、自动装配原理、AOP 实现、ThreadLocal 模式、缓存降级、可靠消息等关键设计。通过 Template 实战部分，展示了每个框架模块在真实业务中的具体调用位置。希望这份文档能帮助你快速掌握框架全貌，并具备搭建自己企业级框架的能力。
