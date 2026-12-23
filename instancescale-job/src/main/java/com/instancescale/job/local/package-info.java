/**
 * 本地 Cron 调度，不依赖 XXL Admin。
 * <p>
 * {@code LocalAutoJobRegistrar} 在 Bean 初始化后扫描 {@code @AutoJob}，
 * 交给 {@code instancescaleLocalJobScheduler}。仅 {@code instancescale.job.mode=local}（默认）时由 {@code config} 注册。
 */
package com.instancescale.job.local;
