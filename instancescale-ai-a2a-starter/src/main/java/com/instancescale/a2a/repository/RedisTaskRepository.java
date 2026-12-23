package com.instancescale.a2a.repository;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONReader;
import com.alibaba.fastjson2.JSONWriter;
import com.instancescale.a2a.model.Task;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

/**
 * Redis 任务仓库：跨实例共享 A2A Task 状态，带 TTL。
 * <p>使用 fastjson2 自动类型信息序列化 {@link Task}（含 Spring AI Message）。
 */
@Slf4j
public class RedisTaskRepository implements TaskRepository {

    private static final String KEY_PREFIX = "instancescale:a2a:task:";
    private static final JSONWriter.Feature[] WRITE = {
            JSONWriter.Feature.WriteClassName,
            JSONWriter.Feature.FieldBased
    };
    private static final JSONReader.Feature[] READ = {
            JSONReader.Feature.SupportAutoType,
            JSONReader.Feature.FieldBased
    };

    private final StringRedisTemplate redis;
    private final Duration ttl;

    public RedisTaskRepository(StringRedisTemplate redis, Duration ttl) {
        this.redis = redis;
        this.ttl = ttl == null ? Duration.ofMinutes(10) : ttl;
    }

    @Override
    public void save(Task task) {
        if (task == null || task.id() == null) {
            return;
        }
        try {
            String json = JSON.toJSONString(task, WRITE);
            redis.opsForValue().set(KEY_PREFIX + task.id(), json, ttl);
        } catch (Exception e) {
            log.warn("[A2A] RedisTaskRepository.save failed id={}: {}", task.id(), e.getMessage());
            throw e instanceof RuntimeException re ? re : new IllegalStateException(e);
        }
    }

    @Override
    public Task findById(String id) {
        if (id == null) {
            return null;
        }
        try {
            String json = redis.opsForValue().get(KEY_PREFIX + id);
            if (json == null || json.isBlank()) {
                return null;
            }
            return JSON.parseObject(json, Task.class, READ);
        } catch (Exception e) {
            log.warn("[A2A] RedisTaskRepository.findById failed id={}: {}", id, e.getMessage());
            return null;
        }
    }
}
