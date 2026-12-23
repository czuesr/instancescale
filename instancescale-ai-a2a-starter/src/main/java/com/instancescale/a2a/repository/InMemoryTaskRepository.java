package com.instancescale.a2a.repository;

import com.instancescale.a2a.model.Task;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 进程内内存任务仓库（默认实现，供开发/测试环境使用）。
 *
 * <p>A2A Task 的临时存储实现：基于 ConcurrentHashMap 提供线程安全的任务存储。</p>
 *
 * <p>设计说明：</p>
 * <ul>
 *   <li>线程安全：内部使用 {@link ConcurrentHashMap}；</li>
 *   <li>防内存泄漏：任务带过期时间（默认 10 分钟），保存时按创建时间刷新，后台定时线程周期清理过期任务；</li>
 *   <li>生产环境建议由应用侧以 Redis 实现替换（见 {@link TaskRepository} 注释）。</li>
 * </ul>
 *
 * <p>A2A 协议的 Task 生命周期管理：保存 SUBMITTED → WORKING → COMPLETED/FAILED/CANCELED 状态，
 * 过期后自动清理，避免内存泄漏。</p>
 */
@Slf4j
public class InMemoryTaskRepository implements TaskRepository {

    /**
     * 存储的 value：任务本体 + 创建时间（用于过期清理）。
     */
    private record TaskEntry(Task task, Instant createdAt) {}

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);
    private static final long CLEAN_INTERVAL_SECONDS = 60;

    private final Map<String, TaskEntry> store = new ConcurrentHashMap<>();
    private final Duration ttl;
    private final ScheduledExecutorService cleaner;

    public InMemoryTaskRepository() {
        this(DEFAULT_TTL);
    }

    /**
     * @param ttl 任务过期时长，超过后将被后台清理
     */
    public InMemoryTaskRepository(Duration ttl) {
        this.ttl = ttl != null ? ttl : DEFAULT_TTL;
        this.cleaner = new ScheduledThreadPoolExecutor(1, r -> {
            Thread thread = new Thread(r, "a2a-task-repository-cleaner");
            thread.setDaemon(true);
            return thread;
        });
        this.cleaner.scheduleAtFixedRate(this::cleanExpired, CLEAN_INTERVAL_SECONDS, CLEAN_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    @Override
    public void save(Task task) {
        if (task == null || task.id() == null) {
            return;
        }
        store.put(task.id(), new TaskEntry(task, Instant.now()));
    }

    @Override
    public Task findById(String id) {
        if (id == null) {
            return null;
        }
        TaskEntry entry = store.get(id);
        if (entry == null) {
            return null;
        }
        if (isExpired(entry)) {
            store.remove(id, entry);
            return null;
        }
        return entry.task();
    }

    private void cleanExpired() {
        int before = store.size();
        store.entrySet().removeIf(e -> isExpired(e.getValue()));
        int removed = before - store.size();
        if (removed > 0) {
            log.info("[A2A] 内存任务仓库清理过期任务 {} 个，剩余 {} 个", removed, store.size());
        }
    }

    private boolean isExpired(TaskEntry entry) {
        return Duration.between(entry.createdAt(), Instant.now()).compareTo(ttl) > 0;
    }
}
