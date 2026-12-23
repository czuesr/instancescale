package com.instancescale.feign.fallback;

import com.instancescale.feign.statistics.FeignStatisticsCollector;
import com.instancescale.model.api.response.ApiResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.openfeign.FallbackFactory;
import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * Feign 降级工厂抽象基类
 * ============================================================
 * 实现 Spring Cloud OpenFeign 的 FallbackFactory 接口，
 * 提供统一的降级处理模板方法，子类只需实现 createFallbackInstance()。
 *
 * FallbackFactory 模式 vs Fallback 模式：
 * - Fallback：降级实例在 Feign Client 初始化时就创建，无法获取异常信息
 * - FallbackFactory：在运行时动态创建降级实例，可以访问触发降级的 Throwable
 *   本类选择 FallbackFactory 模式，便于：
 *   1. 记录降级原因（异常类型、堆栈）
 *   2. 按异常类型执行不同的降级策略
 *   3. 上报降级监控指标
 *
 * 模板方法模式：
 * ┌──────────────────────────────────────────────────────┐
 * │  create(Throwable cause)                             │
 * │    1. logFallbackTrigger(cause)     → 记录降级日志    │
 * │    2. recordFallbackMetrics(cause)  → 上报监控指标    │
 * │    3. createFallbackInstance(cause) → 创建降级实例    │
 * └──────────────────────────────────────────────────────┘
 *
 * 子类使用示例：
 * public class OrderServiceFallbackFactory extends AbstractFallbackFactory<OrderService> {
 *     protected String getServiceName() { return "order-service"; }
 *     protected OrderService createFallbackInstance(Throwable cause) {
 *         return new OrderService() {
 *             public ApiResult<Order> getOrder(String id) {
 *                 logFallbackMethod("getOrder", id);
 *                 return fallbackResult(null, "订单服务不可用");
 *             }
 *         };
 *     }
 * }
 */
@Slf4j
public abstract class AbstractFallbackFactory<T> implements FallbackFactory<T> {

    /**
     * 统计收集器（可选注入）
     * 当 classpath 中存在 FeignStatisticsCollector 时自动注入，
     * 用于记录降级事件到 Micrometer 指标。
     */
    @Autowired(required = false)
    protected FeignStatisticsCollector statisticsCollector;

    /**
     * 获取当前降级工厂关联的服务名称
     * 子类必须实现，用于日志记录和监控指标标识
     */
    protected abstract String getServiceName();

    /**
     * 创建降级实例（模板方法）
     * 按顺序执行：记录日志 → 上报指标 → 创建降级实例
     *
     * @param cause 触发降级的异常
     * @return 降级代理对象
     */
    /**
     * 创建降级实例（模板方法）
     * 【模板方法模式】按顺序执行三个步骤：
     * 1. logFallbackTrigger(cause)     → 记录降级日志（ERROR 级别，包含完整堆栈）
     * 2. recordFallbackMetrics(cause)  → 上报监控指标（Micrometer Counter）
     * 3. createFallbackInstance(cause) → 创建降级实例（子类实现具体降级逻辑）
     *
     * 为什么用模板方法模式：
     * - 降级日志记录和指标上报是通用逻辑，不需要每个子类重复实现
     * - 子类只需关注降级业务逻辑（createFallbackInstance）
     * - 符合开闭原则：新增降级策略只需添加子类
     */
    @Override
    public T create(Throwable cause) {
        logFallbackTrigger(cause);
        recordFallbackMetrics(cause);
        return createFallbackInstance(cause);
    }

    /**
     * 记录降级触发日志
     * 输出 ERROR 级别日志，包含异常完整堆栈
     */
    protected void logFallbackTrigger(Throwable cause) {
        log.error("[feign][fallback] 触发降级 | service={}", getServiceName(), cause);
    }

    /**
     * 上报降级监控指标
     * 通过 FeignStatisticsCollector.recordFallback() 记录到 Micrometer，
     * 可在 Prometheus/Grafana 面板中监控降级频率。
     */
    protected void recordFallbackMetrics(Throwable cause) {
        if (statisticsCollector != null) {
            statisticsCollector.recordFallback(
                    getServiceName(),
                    "unknown",
                    "unknown",
                    cause.getClass().getSimpleName()
            );
        }
    }

    /**
     * 创建降级实例（抽象方法）
     * 子类实现具体的降级逻辑，返回 Feign 接口的降级代理对象。
     */
    protected abstract T createFallbackInstance(Throwable cause);

    /**
     * 记录降级方法执行日志
     * 在降级方法被调用时输出 WARN 级别日志，包含方法名和参数。
     */
    protected void logFallbackMethod(String methodName, Object... args) {
        log.warn("[feign][fallback] 执行降级方法 | service={} method={} args={}",
                getServiceName(), methodName, Arrays.toString(args));
    }

    /**
     * 记录降级方法执行日志（使用 Method 对象）
     */
    protected void logFallbackMethod(Method method, Object... args) {
        logFallbackMethod(method.getName(), args);
    }

    /**
     * 构建降级响应（泛型便捷方法）
     * 【标准化降级响应】返回包含错误码和默认值的 ApiResult 对象
     *
     * 设计原则：
     * - 降级响应必须有明确的错误码（FALLBACK），便于前端识别
     * - 降级响应可以携带默认值（降级数据优于完全报错）
     * - 降级响应格式与正常响应一致（ApiResult 泛型封装）
     *
     * 使用示例：
     *   return fallbackResult(null, "订单服务不可用");
     *   // 返回：ApiResult{code="FALLBACK", message="订单服务不可用", data=null}
     *
     * @param defaultValue 降级时返回的默认值（如 null、空列表、false 等）
     * @param message      降级原因描述（用于日志和前端提示）
     * @return 标准化的降级响应
     */
    protected <R> ApiResult<R> fallbackResult(R defaultValue, String message) {
        return ApiResult.error("FALLBACK", message, defaultValue);
    }
}
