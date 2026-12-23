package com.instancescale.lock.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 分布式锁注解。
 * <p>
 * 标注在<strong>方法</strong>上，基于 Redisson 实现分布式互斥锁，
 * 用于保护并发场景下的共享资源访问。
 * 切面 {@link com.instancescale.lock.aspect.DistributedLockAspect} 会在方法执行前
 * 自动获取锁，执行完毕或异常时释放锁。类级注解不会生效。
 * </p>
 *
 * <p>锁的生命周期管理:</p>
 * <ul>
 *     <li>获取锁: 通过 Redisson 的 tryLock 方法尝试获取锁</li>
 *     <li>持有锁: 在方法执行期间持有锁，防止其他线程并发访问</li>
 *     <li>释放锁: 在 finally 块中检查锁状态并释放，确保异常情况下也能释放</li>
 * </ul>
 *
 * <p>使用示例:</p>
 * <pre>
 * &#64;DistributedLock(key = "#orderId", waitTime = 5)
 * public void processOrder(Long orderId) { ... }
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/22 23:53
 * @see com.instancescale.lock.aspect.DistributedLockAspect
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DistributedLock {

    /**
     * 获取锁的最大等待时间（秒）。
     * <p>
     * 默认值为 0，表示获取不到锁时立即抛出异常。
     * 当设置为正数时，线程会等待指定时间尝试获取锁，
     * 超时后抛出异常。
     * </p>
     *
     * @return 等待时间（秒），0 表示立即失败
     */
    long waitTime() default 0L;

    /**
     * 锁的 Key 表达式（支持 SpEL 表达式）。
     * <p>
     * 通过 SpEL 动态解析方法参数生成锁的唯一标识。
     * 锁的完整 Key 格式为: {@code prefix + 全限定类名:方法名 + "::" + SpEL表达式动态值}
     * </p>
     *
     * <p>支持的 SpEL 表达式示例:</p>
     * <ul>
     *     <li>{@code "#userId"} - 直接引用方法参数</li>
     *     <li>{@code "#user.id"} - 访问参数对象的属性</li>
     *     <li>{@code "'order:' + #orderId"} - 字符串拼接生成复合 Key</li>
     * </ul>
     *
     * @return SpEL 表达式字符串，用于动态生成锁的唯一标识
     */
    String key() default "";
}
