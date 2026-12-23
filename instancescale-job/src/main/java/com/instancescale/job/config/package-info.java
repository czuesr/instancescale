/**
 * {@code instancescale.job} 自动装配。
 * <p>
 * {@code mode=local}（默认）启用有界 {@code ThreadPoolTaskScheduler}，并扫描 {@code @AutoJob}。
 * {@code mode=xxl} 且 classpath 有 XXL 执行器时，注册 {@code XxlJobSpringExecutor}。
 * 两种模式互斥，由 {@code JobProperties} 切换。见仓库根 {@code CAPABILITY.md}。
 */
package com.instancescale.job.config;
