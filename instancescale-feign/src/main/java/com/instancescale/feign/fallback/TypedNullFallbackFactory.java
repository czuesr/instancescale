package com.instancescale.feign.fallback;
import com.instancescale.feign.statistics.FeignStatisticsCollector;
import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.errorcode.BaseErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Optional;
/**
 * 统一空值降级工厂（全局兜底）
 * ============================================================
 * 当 Feign Client 未配置 fallbackFactory 时，本类通过 BeanPostProcessor
 * 自动注入为兜底降级工厂，确保任何 Feign 调用失败时都能返回安全的默认值。
 *
 * 核心机制：JDK 动态代理
 * ┌──────────────────────────────────────────────────────────┐
 * │  1. create(Throwable cause) 被调用（Feign 调用失败触发）  │
 * │  2. 记录降级日志 + 上报监控指标                            │
 * │  3. 通过 Proxy.newProxyInstance() 创建 Feign 接口的代理   │
 * │  4. 代理的 InvocationHandler 根据返回类型自动构造默认值：   │
 * │     - void/Void → null                                   │
 * │     - ApiResult  → ApiResult.error(RPC_EXCEPTION, ...)   │
 * │     - 基本类型   → 类型默认值（false/0/0.0 等）            │
 * │     - Optional   → Optional.empty()                      │
 * │     - 其他引用类型 → null                                 │
 * └──────────────────────────────────────────────────────────┘
 *
 * 与 AbstractFallbackFactory 的区别：
 * - AbstractFallbackFactory：需子类继承并实现，适用于明确知道返回类型的场景
 * - TypedNullFallbackFactory：全自动，无需子类，通过类型推断返回安全默认值
 *
 * 配置方式：由 FeignGlobalNullFallbackBeanPostProcessor 自动注入，
 * 无需手动配置。仅在 Feign Client 未配置 fallback/fallbackFactory 时生效。
 *
 * @author instancescale
 */
@Slf4j
public class TypedNullFallbackFactory implements FallbackFactory<Object>, ApplicationContextAware {

    /** 被降级的 Feign 接口类型（如 OrderService.class） */
    private final Class<?> feignInterface;

    /** 远程服务名称（用于日志和监控标识） */
    private final String remoteServiceName;

    /** Spring 应用上下文，用于获取 FeignStatisticsCollector Bean */
    private ApplicationContext applicationContext;

    public TypedNullFallbackFactory(Class<?> feignInterface, String remoteServiceName) {
        this.feignInterface = feignInterface;
        this.remoteServiceName = remoteServiceName;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }

    /**
     * 创建降级代理实例
     * 使用 JDK 动态代理为 Feign 接口创建代理对象，
     * 代理的所有方法调用都会由 NullFallbackInvocationHandler 处理。
     *
     * @param cause 触发降级的异常
     * @return Feign 接口的降级代理对象
     */
    /**
     * 创建降级代理实例
     * 【核心机制：JDK 动态代理】
     * 1. 记录降级日志 + 上报监控指标
     * 2. 通过 Proxy.newProxyInstance() 创建 Feign 接口的代理对象
     * 3. 代理的所有方法调用都会由 NullFallbackInvocationHandler 处理
     * 4. InvocationHandler 根据返回类型自动构造安全的默认值
     *
     * 为什么用 JDK 动态代理而非子类继承：
     * - Feign 接口可能是接口或抽象类，JDK 动态代理更通用
     * - 不需要为每个 Feign 接口创建降级实现类
     * - 通过类型推断自动返回安全默认值，零配置
     */
    @Override
    public Object create(Throwable cause) {
        // 记录降级日志：包含远程服务名、Feign 接口类型、异常堆栈
        log.error("[feign][fallback] 统一 ApiResult(RPC_EXCEPTION) 降级 | remoteService={} clientInterface={}", remoteServiceName, feignInterface.getName(), cause);
        // 上报降级监控指标到 Micrometer（可选，无统计 Bean 时跳过）
        recordFallbackMetrics(cause);
        // 创建 JDK 动态代理：代理 Feign 接口，所有方法调用由 NullFallbackInvocationHandler 处理
        return Proxy.newProxyInstance(feignInterface.getClassLoader(), new Class<?>[]{feignInterface}, new NullFallbackInvocationHandler());
    }

    /**
     * 上报降级监控指标
     * 从 ApplicationContext 中获取 FeignStatisticsCollector（可选依赖），
     * 记录降级事件到 Micrometer 指标体系。
     */
    private void recordFallbackMetrics(Throwable cause) {
        FeignStatisticsCollector collector = null;
        if (applicationContext != null) {
            try {
                collector = applicationContext.getBean(FeignStatisticsCollector.class);
            } catch (BeansException ignored) {
                // 无统计 bean 时跳过（非 fatal）
            }
        }
        if (collector != null) {
            collector.recordFallback(remoteServiceName, "global-null-fallback", "global-null-fallback", cause.getClass().getSimpleName());
        }
    }

    /**
     * 空值降级调用处理器
     * 根据方法返回类型自动构造安全的默认值，确保调用方不会收到 null 导致 NPE。
     *
     * 类型安全映射：
     * - void.class / Void.class → null
     * - ApiResult.class → ApiResult.error(RPC_EXCEPTION, msg, null)
     * - boolean.class → false
     * - char.class → '\0'
     * - long.class → 0L
     * - double.class → 0.0d
     * - float.class → 0.0f
     * - short.class → (short) 0
     * - byte.class → (byte) 0
     * - int.class / 其他基本类型 → 0
     * - Optional.class → Optional.empty()
     * - 其他引用类型 → null
     */
    /**
     * 空值降级调用处理器
     * 【类型安全映射】根据方法返回类型自动构造安全的默认值
     *
     * 设计原则：
     * 1. 降级返回值必须是"安全默认值"，确保调用方不会收到 null 导致 NPE
     * 2. ApiResult 类型返回错误码 RPC_EXCEPTION，便于前端识别降级状态
     * 3. 基本类型返回类型默认值（false/0/0.0 等），遵循"安全默认"原则
     * 4. Optional 类型返回 Optional.empty()，避免空指针
     *
     * 类型安全映射表：
     * - void.class / Void.class → null（无返回值方法）
     * - ApiResult.class → ApiResult.error(RPC_EXCEPTION, msg, null)（标准化错误响应）
     * - boolean.class → false（安全默认：不放行）
     * - char.class → '\0'（空字符）
     * - long.class → 0L（计数/ID 默认值）
     * - double.class → 0.0d（金额/比例默认值）
     * - float.class → 0.0f
     * - short.class → (short) 0
     * - byte.class → (byte) 0
     * - int.class / 其他基本类型 → 0
     * - Optional.class → Optional.empty()（安全空值）
     * - 其他引用类型 → null（最后兜底）
     */
    private static final class NullFallbackInvocationHandler implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            Class<?> returnType = method.getReturnType();
            // void/Void 方法：直接返回 null
            if (returnType == void.class || returnType == Void.class) {
                return null;
            }
            // ApiResult 类型：返回标准化错误响应（包含错误码 RPC_EXCEPTION）
            if (ApiResult.class.isAssignableFrom(returnType)) {
                return ApiResult.error(BaseErrorCode.RPC_EXCEPTION.getErrorCode(), BaseErrorCode.RPC_EXCEPTION.getErrorMsg(), null);
            }
            // 基本类型：返回类型默认值（防止 unboxing 导致 NPE）
            if (returnType.isPrimitive()) {
                if (returnType == boolean.class) {
                    return false;
                }
                if (returnType == char.class) {
                    return '\0';
                }
                if (returnType == long.class) {
                    return 0L;
                }
                if (returnType == double.class) {
                    return 0.0d;
                }
                if (returnType == float.class) {
                    return 0.0f;
                }
                if (returnType == short.class) {
                    return (short) 0;
                }
                if (returnType == byte.class) {
                    return (byte) 0;
                }
                return 0;
            }
            // Optional 类型：返回 Optional.empty()
            if (returnType == Optional.class) {
                return Optional.empty();
            }
            // 其他引用类型：返回 null（最后兜底）
            return null;
        }
    }
}
