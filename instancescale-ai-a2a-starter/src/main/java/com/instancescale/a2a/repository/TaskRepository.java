package com.instancescale.a2a.repository;

import com.instancescale.a2a.model.Task;

/**
 * 任务仓库：按 taskId 保存 / 查询 A2A 任务。
 *
 * <p>A2A Task 的持久化抽象，支持多种实现策略：</p>
 * <ul>
 *   <li>默认实现 {@link InMemoryTaskRepository}：基于 ConcurrentHashMap + TTL 清理，适合开发/测试；</li>
 *   <li>生产实现：应用侧可提供基于 Redis/MySQL 的实现并以 {@code @Bean} 覆盖。</li>
 * </ul>
 *
 * <p>设计原则：通过 @ConditionalOnMissingBean 保证默认实现可被替换，
 * 应用侧只需声明同类型 Bean 即可自动覆盖。</p>
 */
public interface TaskRepository {

    /**
     * 保存任务（新增或覆盖同 taskId）。
     */
    void save(Task task);

    /**
     * 按任务 ID 查询。
     *
     * @param id 任务 ID
     * @return 任务，不存在返回 null
     */
    Task findById(String id);
}