/**
 * {@code instancescale.ratelimit} 自动装配与配置。
 * <p>
 * 默认开启。{@code mode=MEMORY} 使用进程内滑动窗口；{@code mode=REDIS} 按 {@code algorithm}
 * 选择滑动窗口（默认）或固定窗口。配了 Redis 却没有 {@code StringRedisTemplate} 时降级为内存实现。
 * 切面与 429 适配也在此注册；Web 适配只在 Web 应用中生效。
 */
package com.instancescale.ratelimit.config;
