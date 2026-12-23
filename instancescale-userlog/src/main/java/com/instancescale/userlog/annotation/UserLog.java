package com.instancescale.userlog.annotation;
import com.instancescale.userlog.enums.UserActionType;
import java.lang.annotation.*;

/**
 * 用户操作日志注解 —— 本模块的核心入口
 * ============================================================
 * 设计目标：以零侵入的方式记录用户行为日志，通过 AOP 切面拦截被标注方法，
 * 在方法执行前后自动采集上下文信息（用户、设备、请求、链路追踪等），
 * 并通过 {@link com.instancescale.userlog.sender.UserLogSender} 异步投递到 MQ 或日志系统。
 *
 * 工作流程：
 * 1. 开发者在 Controller/Service 方法上标注 @UserLog
 * 2. Spring AOP 代理拦截调用，进入 {@link com.instancescale.userlog.aspect.UserLogAspect}
 * 3. 切面读取注解属性，决定是否记录、记录哪些字段
 * 4. 方法执行完成后（成功/失败），构造 UserActionLog 并异步发送
 *
 * 注意事项：
 * - 由于使用 @Around 环绕通知，注解必须加在 Spring Bean 的 public 方法上
 * - SpEL 表达式中可通过 #paramName 引用方法参数，#result 引用返回值
 * - 日志发送为异步操作，不会影响主流程性能
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface UserLog {

    /**
     * 操作类型（必填）
     * 定义用户行为的分类，如 LOGIN、LOGOUT 等，对应 {@link UserActionType} 枚举。
     * 该类型同时用于 MQ 消息的 tag 路由，便于消费者按类型过滤处理。
     */
    UserActionType type();

    /**
     * 模块名称
     * 标识该操作所属的业务模块，用于日志的模块维度检索和统计。
     * 留空则不记录模块信息。
     */
    String module() default "";

    /**
     * 操作描述
     * 支持 SpEL 表达式，可动态拼接描述信息。
     * 示例：@UserLog(desc = "'用户登录系统: ' + #username")
     * 若未配置，回退到 UserActionType.description。
     */
    String desc() default "";

    /**
     * 业务类型
     * 细粒度的业务分类标签，可与 module 配合使用。
     * 例如：module=order, businessType=pay_success
     */
    String businessType() default "";

    /**
     * 业务ID（SpEL 表达式）
     * 记录与操作关联的业务实体 ID，支持 SpEL 动态取值。
     * 示例：@UserLog(businessId = "#orderId")
     * 存储到 UserActionLog.businessId 字段，便于按业务 ID 反查操作记录。
     */
    String businessId() default "";

    /**
     * 业务名称（SpEL 表达式）
     * 记录与操作关联的业务实体名称，支持 SpEL 动态取值。
     * 示例：@UserLog(businessName = "#productName")
     */
    String businessName() default "";

    /**
     * 是否记录请求参数
     * 开启后会将方法入参 JSON 序列化存储到 requestParams 字段。
     * 注意：大对象参数可能导致序列化开销或数据截断，可通过 maxParamsLength 控制。
     * 默认开启，敏感接口建议关闭以避免泄露。
     */
    boolean logParams() default true;

    /**
     * 是否记录响应结果
     * 开启后会将方法返回值 JSON 序列化（截断至 500 字符）存储到 responseSummary 字段。
     * 用于调试和审计，默认关闭以减少数据量。
     */
    boolean logResult() default false;

    /**
     * 操作失败时是否记录
     * 控制方法抛出异常时是否仍然生成日志记录。
     * 默认 true：失败也要记录，便于排查问题和监控错误率。
     * 设为 false 则仅记录成功操作。
     */
    boolean logOnError() default true;

    /**
     * 条件表达式（SpEL）
     * 只有表达式求值为 true 时才生成日志，否则跳过。
     * 示例：@UserLog(condition = "#result != null && #result.success")
     * 常见用途：仅记录特定条件下的操作，减少日志噪音。
     */
    String condition() default "";

    /**
     * 扩展数据获取表达式（SpEL）
     * 必须返回 Map&lt;String, Object&gt; 类型，其内容会合并到 UserActionLog.extra 字段。
     * 示例：@UserLog(extraData = "{orderNo: #orderNo, amount: #amount}")
     * 用于附加额外的业务上下文信息。
     */
    String extraData() default "";
}