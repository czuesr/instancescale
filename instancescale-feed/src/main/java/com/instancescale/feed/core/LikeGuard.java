package com.instancescale.feed.core;

import com.instancescale.feed.config.FeedProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 点赞态守卫：Redis Set + Lua 原子 toggle（对标抖音热路径）。
 * <p>列表读路径用 {@link #areLiked} 一次 pipeline，避免 N 次 SISMEMBER。</p>
 */
public class LikeGuard {

    private static final Logger log = LoggerFactory.getLogger(LikeGuard.class);

    private static final DefaultRedisScript<Long> TOGGLE_SCRIPT = new DefaultRedisScript<>();

    static {
        TOGGLE_SCRIPT.setResultType(Long.class);
        // ARGV[1]=userId ARGV[2]=ttlSeconds；toggle 后刷新 EXPIRE
        TOGGLE_SCRIPT.setScriptText(
                "local liked\n"
                        + "if redis.call('SISMEMBER', KEYS[1], ARGV[1]) == 1 then\n"
                        + "  redis.call('SREM', KEYS[1], ARGV[1]); liked = 0\n"
                        + "else\n"
                        + "  redis.call('SADD', KEYS[1], ARGV[1]); liked = 1\n"
                        + "end\n"
                        + "local ttl = tonumber(ARGV[2])\n"
                        + "if ttl and ttl > 0 then redis.call('EXPIRE', KEYS[1], ttl) end\n"
                        + "return liked\n");
    }

    private final StringRedisTemplate redis;
    private final FeedProperties properties;
    private final FeedMetrics metrics;

    public LikeGuard(StringRedisTemplate redis, FeedProperties properties) {
        this(redis, properties, FeedMetrics.NOOP);
    }

    public LikeGuard(StringRedisTemplate redis, FeedProperties properties, FeedMetrics metrics) {
        this.redis = redis;
        this.properties = properties;
        this.metrics = metrics == null ? FeedMetrics.NOOP : metrics;
    }

    public boolean isLiked(Long contentId, Long userId) {
        if (contentId == null || userId == null) {
            return false;
        }
        Boolean member = redis.opsForSet().isMember(key(contentId), userId.toString());
        return Boolean.TRUE.equals(member);
    }

    /**
     * Feed/列表批量点赞态：1 次 pipeline SISMEMBER。
     */
    public Map<Long, Boolean> areLiked(Collection<Long> contentIds, Long userId) {
        if (userId == null || contentIds == null || contentIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(contentIds));
        ids.removeIf(id -> id == null);
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            RedisSerializer<String> ser = redis.getStringSerializer();
            byte[] member = ser.serialize(userId.toString());
            List<Object> raw = redis.executePipelined((RedisCallback<Object>) connection -> {
                for (Long id : ids) {
                    connection.sIsMember(ser.serialize(key(id)), member);
                }
                return null;
            });
            Map<Long, Boolean> out = new HashMap<>(ids.size() * 2);
            for (int i = 0; i < ids.size(); i++) {
                boolean liked = raw != null && i < raw.size() && Boolean.TRUE.equals(raw.get(i));
                out.put(ids.get(i), liked);
            }
            return out;
        } catch (Exception e) {
            // pipeline 失败降级为逐条 SISMEMBER；打 warn 避免静默放大 RTT
            log.warn("[LikeGuard] areLiked pipeline fallback sequential: {}", e.getMessage());
            Map<Long, Boolean> fallback = new HashMap<>(ids.size() * 2);
            for (Long id : ids) {
                fallback.put(id, isLiked(id, userId));
            }
            return fallback;
        }
    }

    /**
     * @return true 表示本次变为「已点赞」；false 表示变为「取消点赞」
     */
    public boolean toggle(Long contentId, Long userId) {
        if (contentId == null || userId == null) {
            return false;
        }
        long ttl = properties.getLikeTtl() == null ? 0L : Math.max(0L, properties.getLikeTtl().toSeconds());
        Long result = redis.execute(
                TOGGLE_SCRIPT,
                Collections.singletonList(key(contentId)),
                userId.toString(),
                Long.toString(ttl));
        boolean liked = result != null && result == 1L;
        metrics.like(liked);
        return liked;
    }

    public long likeCount(Long contentId) {
        Long size = redis.opsForSet().size(key(contentId));
        return size == null ? 0 : size;
    }

    private String key(Long contentId) {
        return properties.getLikeKeyPrefix() + contentId;
    }
}
