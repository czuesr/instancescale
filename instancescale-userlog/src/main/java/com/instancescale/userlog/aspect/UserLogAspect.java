package com.instancescale.userlog.aspect;

import com.alibaba.fastjson2.JSON;
import com.instancescale.common.context.UserContext;
import com.instancescale.trace.TraceContext;
import com.instancescale.userlog.annotation.UserLog;
import com.instancescale.userlog.config.UserLogProperties;
import com.instancescale.userlog.model.UserActionLog;
import com.instancescale.userlog.model.UserActionLogMessage;
import com.instancescale.userlog.sender.UserLogSender;
import com.instancescale.userlog.spel.UserLogExpressionEvaluator;
import com.instancescale.userlog.util.DeviceUtils;
import com.instancescale.userlog.util.UserLogParamMasker;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * 用户操作日志切面 —— AOP 注解处理核心
 * ============================================================
 * 本类是 @UserLog 注解的处理器，采用 @Around 环绕通知拦截所有标注了 @UserLog 的方法。
 *
 * AOP 处理流程：
 * ┌─────────────────────────────────────────────────────────┐
 * │  1. 方法执行前：记录 startTime，准备上下文                   │
 * │  2. 执行目标方法 (joinPoint.proceed())                    │
 * │  3. 方法执行后（finally 块）：                              │
 * │     a. 判断是否需要记录（成功记录 or 失败记录）               │
 * │     b. 评估 SpEL 条件表达式                                 │
 * │     c. 构建 UserActionLog（用户信息、请求信息、链路ID等）     │
 * │     d. 异步发送到 MQ/日志系统                               │
 * └─────────────────────────────────────────────────────────┘
 *
 * 关键设计决策：
 * - 日志记录放在 finally 块中，确保无论成功失败都能记录
 * - 日志记录失败不会影响业务方法的正常执行（catch 住所有异常）
 * - 通过 UserLogSender 接口实现异步发送，解耦日志采集与投递
 * - 集成框架 TraceContext 写入链路 ID
 */
@Slf4j
@Aspect
public class UserLogAspect {

    /** 全局配置：服务名称、参数最大长度等 */
    private final UserLogProperties properties;

    /** 日志发送器，通过策略模式支持 MQ 发送或本地日志降级 */
    private final UserLogSender logSender;

    /** SpEL 表达式求值器，用于动态解析注解中的表达式 */
    private final UserLogExpressionEvaluator expressionEvaluator;

    public UserLogAspect(UserLogProperties properties,
                         UserLogSender logSender,
                         UserLogExpressionEvaluator expressionEvaluator) {
        this.properties = properties;
        this.logSender = logSender;
        this.expressionEvaluator = expressionEvaluator;
    }

    /**
     * 核心环绕通知 —— 拦截所有标注 @UserLog 的方法
     *
     * @param joinPoint AOP 连接点，包含方法签名、参数、目标对象等元数据
     * @param userLog   用户操作日志注解实例，包含日志配置
     * @return 目标方法的返回值（透传，不修改）
     * @throws Throwable 目标方法抛出的任何异常都会原样传播
     */
    @Around("@annotation(userLog)")
    public Object around(ProceedingJoinPoint joinPoint, UserLog userLog) throws Throwable {
        Object target = joinPoint.getTarget();
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        Object[] args = joinPoint.getArgs();
        long startTime = System.currentTimeMillis();
        Object result = null;
        String errorMessage = null;
        boolean success = true;
        Integer resultCode = 200;

        try {
            // 执行目标方法，获取返回值
            result = joinPoint.proceed();
            return result;
        } catch (Throwable e) {
            // 方法执行异常：标记失败，记录错误信息，然后重新抛出异常
            success = false;
            errorMessage = e.getMessage();
            resultCode = 500;
            throw e;
        } finally {
            // 【关键设计】日志记录放在 finally 块中，确保无论成功失败都能记录
            // 这是用户行为审计的核心：即使业务方法抛出异常，日志仍然会生成
            // 异步策略：日志发送通过 UserLogSender.send() 异步执行，不阻塞业务线程
            // 同步策略：如果使用 LoggingUserLogSender，log.info() 会同步写入日志框架
            //          但可通过 logback 的 AsyncAppender 配置异步 appender 来异步化
            try {
                // 仅在以下情况记录日志：
                //   1. 方法执行成功（success=true）
                //   2. 方法执行失败 且 注解配置 logOnError=true（默认 true）
                // 同时需要满足 SpEL 条件表达式（如有配置）
                if (success || userLog.logOnError()) {
                    if(checkCondition(userLog, method, args, target, result, errorMessage)){
                        recordLog(userLog, method, args, target, result, errorMessage, startTime, success, resultCode);
                    }
                }
            } catch (Exception e) {
                // 日志记录失败不影响业务方法，仅打印错误日志
                // 这是 AOP 日志记录的安全原则：日志采集永远不能成为业务阻塞点
                log.error("Failed to record user action log: " + e, e);
            }
        }
    }

    /**
     * 评估 @UserLog 注解中的 condition SpEL 表达式
     * 空条件视为始终满足，直接返回 true
     *
     * @return true 表示应记录日志，false 表示跳过
     */
    private boolean checkCondition(UserLog userLog, Method method, Object[] args,
                                   Object target, Object result, String errorMessage) {
        String condition = userLog.condition();
        if (StringUtils.isBlank(condition)) {
            return true;
        }
        return expressionEvaluator.evaluateAsBoolean(condition, method, args, target, result, errorMessage);
    }

    /**
     * 构建 UserActionLog 并发送
     *
     * 该方法负责采集完整的用户操作日志信息，包括：
     * - 基础信息：日志ID、操作类型、操作分类、来源服务
     * - SpEL 动态字段：描述、业务ID、业务名称（通过表达式求值）
     * - 请求上下文：URL、HTTP方法、客户端IP、User-Agent
     * - 设备信息：操作系统、浏览器类型（通过 DeviceUtils 解析 UA）
     * - 自定义头信息：设备ID、应用版本、渠道（从请求头 X-Device-Id 等获取）
     * - 链路追踪：框架 TraceContext
     * - 用户信息：从 UserContext 线程上下文获取
     * - 请求参数/响应结果：可选，受 logParams/logResult 控制
     * - 扩展数据：通过 SpEL 表达式获取 Map 类型的额外数据
     */
    private void recordLog(UserLog userLog, Method method, Object[] args,
                           Object target, Object result, String errorMessage,
                           long startTime, boolean success, Integer resultCode) {
        // 构建日志对象的 Builder 模式，便于按需设置字段
        UserActionLog.UserActionLogBuilder builder = UserActionLog.builder();
        // 生成唯一日志ID（UUID去掉横线，共32位），用于日志去重和链路追踪
        builder.logId(UUID.randomUUID().toString().replace("-", ""));
        builder.actionType(userLog.type());
        // actionCategory 同时作为 RocketMQ 消息的 tag，消费者可按此分类过滤
        builder.actionCategory(userLog.type().getCategory());
        // sourceService 标识日志来源的微服务，便于跨服务日志关联
        builder.sourceService(properties.getServiceName());
        builder.module(StringUtils.isNotBlank(userLog.module()) ? userLog.module() : "");
        builder.businessType(userLog.businessType());
        builder.actionTime(LocalDateTime.now(java.time.ZoneOffset.UTC));
        builder.duration(System.currentTimeMillis() - startTime);
        builder.success(success);
        builder.resultCode(resultCode);
        builder.resultMessage(errorMessage);
        applyUserContext(builder);
        fillRequestInfo(builder);
        if (userLog.logParams()) {
            fillRequestInfo(builder);
        }

        // 解析操作描述：优先使用 SpEL 表达式动态生成，回退到枚举默认描述
        String desc = expressionEvaluator.evaluateAsString(userLog.desc(), method, args, target, result, errorMessage);
        builder.actionDesc(desc != null ? desc : userLog.type().getDescription());

        // SpEL 动态解析业务ID
        if (StringUtils.isNotBlank(userLog.businessId())) {
            String businessId = expressionEvaluator.evaluateAsString(userLog.businessId(), method, args, target, result, errorMessage);
            builder.businessId(businessId);
        }

        // SpEL 动态解析业务名称
        if (StringUtils.isNotBlank(userLog.businessName())) {
            String businessName = expressionEvaluator.evaluateAsString(userLog.businessName(), method, args, target, result, errorMessage);
            builder.businessName(businessName);
        }

        // 序列化请求参数（JSON 格式），超过 maxParamsLength 会被截断
        if (userLog.logParams()) {
            builder.requestParams(UserLogParamMasker.mask(serializeParams(args)));
        }

        // 记录响应结果摘要（截断至 500 字符）
        if (userLog.logResult() && result != null) {
            builder.responseSummary(truncate(JSON.toJSONString(result), 500));
        }

        // SpEL 动态获取扩展数据 Map
        if (StringUtils.isNotBlank(userLog.extraData())) {
            Map<String, Object> extra = expressionEvaluator.evaluateAsMap(userLog.extraData(), method, args, target, result, errorMessage);
            builder.extra(extra);
        }

        fillTraceId(builder);
        applyUserContext(builder);
        fillRequestInfo(builder);

        // 构建最终日志对象
        UserActionLog actionLog = builder.build();
        // 包装为 MQ 消息信封（增加 messageId、createTime 等元数据）
        UserActionLogMessage message = UserActionLogMessage.of(actionLog, properties.getServiceName());
        // 异步发送：通过 UserLogSender 接口解耦，具体实现可能是：
        //   1. RocketMQUserLogSender → MQTemplate.sendAsync() 真正异步
        //   2. LoggingUserLogSender → log.info() 同步输出（由日志框架 appender 控制异步）
        logSender.send(message);
    }

    /**
     * 填充用户上下文信息（从线程上下文 UserContext 获取）
     * 用于标识"谁"执行了该操作。
     * 若上下文为空或用户号为空，则标记为匿名用户。
     */
    private void applyUserContext(UserActionLog.UserActionLogBuilder builder) {
        UserContext ctx = UserContext.get();
        if (ctx != null && StringUtils.isNotBlank(ctx.getUserNo())) {
            builder.userNo(ctx.getUserNo());
            builder.nickname(ctx.getNickname());
            builder.phone(ctx.getPhone());
            return;
        }
        builder.userNo("anonymous");
        builder.nickname("匿名用户");
    }

    /**
     * 填充 HTTP 请求上下文信息
     * 从 Spring RequestContextHolder 获取当前请求，提取：
     * - 请求 URL 和 HTTP 方法
     * - 客户端真实 IP（多级代理穿透）
     * - User-Agent 解析出的设备、操作系统、浏览器信息
     * - 自定义请求头：X-Device-Id、X-App-Version、X-Channel
     *
     * 注意：非 HTTP 上下文（如 MQ 消费者线程）中调用此方法不会报错，返回空值。
     */
    private void fillRequestInfo(UserActionLog.UserActionLogBuilder builder) {
        try {
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                builder.requestUrl(request.getRequestURI());
                builder.requestMethod(request.getMethod());
                builder.clientIp(getClientIp(request));

                String userAgent = request.getHeader("User-Agent");
                builder.userAgent(userAgent);

                DeviceUtils.DeviceInfo deviceInfo = DeviceUtils.parseUserAgent(userAgent);
                builder.os(deviceInfo.getOs());
                builder.browser(deviceInfo.getBrowser());

                String deviceId = request.getHeader("X-Device-Id");
                if (StringUtils.isNotBlank(deviceId)) {
                    builder.deviceId(deviceId);
                }

                String appVersion = request.getHeader("X-App-Version");
                if (StringUtils.isNotBlank(appVersion)) {
                    builder.appVersion(appVersion);
                }

                String channel = request.getHeader("X-Channel");
                if (StringUtils.isNotBlank(channel)) {
                    builder.channel(channel);
                }
            }
        } catch (Exception e) {
            log.info("Failed to get request info", e);
        }
    }

    /**
     * 填充当前请求的 traceId，便于把操作日志和链路日志对上。
     */
    private void fillTraceId(UserActionLog.UserActionLogBuilder builder) {
        String tid = TraceContext.currentTraceId();
        if (StringUtils.isNotBlank(tid)) {
            builder.traceId(tid);
        }
    }

    /**
     * 将方法入参序列化为 JSON 字符串
     * 使用 fastjson2 进行序列化，超过 maxParamsLength 会被截断。
     * 序列化失败时返回 "Serialize failed" 而非抛出异常。
     */
    private String serializeParams(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        try {
            String json = JSON.toJSONString(args);
            return truncate(json, properties.getMaxParamsLength());
        } catch (Exception e) {
            log.warn("Param serialize failed, args length: {}", args.length);
            return "Serialize failed";
        }
    }

    /**
     * 字符串截断工具方法
     * 超过最大长度时添加 "...[truncated]" 后缀，防止日志字段过长。
     */
    private String truncate(String str, int maxLength) {
        if (str == null) {
            return null;
        }
        if (str.length() > maxLength) {
            return str.substring(0, maxLength) + "...[truncated]";
        }
        return str;
    }

    /**
     * 从 HTTP 请求中提取客户端真实 IP 地址
     * 按优先级依次检查以下代理头（常见于 Nginx/负载均衡器）：
     * - X-Forwarded-For（标准代理头，取第一个 IP）
     * - X-Real-IP（Nginx 常用）
     * - Proxy-Client-IP / WL-Proxy-Client-IP（WebLogic）
     * 若均不存在，使用 request.getRemoteAddr()。
     */
    private String getClientIp(HttpServletRequest request) {
        if (properties.isTrustForwardedHeaders()) {
            String[] headers = {"X-Forwarded-For", "X-Real-IP", "Proxy-Client-IP", "WL-Proxy-Client-IP"};
            for (String header : headers) {
                String ip = request.getHeader(header);
                if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
                    return normalizeIp(ip.split(",")[0].trim());
                }
            }
        }
        return normalizeIp(request.getRemoteAddr());
    }

    static String normalizeIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return ip;
        }
        if ("https://example.com/user/juliet".equals(ip) || "::1".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip)) {
            return "127.0.0.1";
        }
        return ip;
    }
}
