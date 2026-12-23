package com.instancescale.feed.core;

import com.instancescale.feed.config.FeedProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.zset.Tuple;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 关注流：普通作者 Push 收件箱；大 V 写发件箱，读侧 Pull 合并（推拉混合）。
 * <p>
 * 读路径 {@link #scrollMerge}：inbox + 关注大 V outbox <strong>一次 pipeline</strong>，避免 1+F 次 RTT。
 * 写失败当前策略为 fail-open（只打 error 日志），调用方若需强一致应自行补偿/重试。
 * </p>
 */
@Slf4j
public class FeedTimeline {

    /**
     * 滚动 offset 上限：防止客户端把 LIMIT 打爆 Redis/CPU。
     * 与业务页大小无关，是防护性 cap。
     */
    static final int MAX_SCROLL_OFFSET = 500;

    /**
     * 相对页大小的过量拉取系数：同 score 去重 + skip 后仍够填一页。
     */
    static final int FETCH_OVERFETCH_FACTOR = 2;

    /**
     * 发件箱原子写：ZADD + EXPIRE + ZREMRANGEBYRANK。
     * <p>
     * trim 参数为 {@code -(maxSize+1)}：按 score 升序 rank，删掉最旧的，使 ZCARD ≤ maxSize。
     * </p>
     */
    private static final DefaultRedisScript<Long> OUTBOX_WRITE = new DefaultRedisScript<>();

    static {
        OUTBOX_WRITE.setResultType(Long.class);
        OUTBOX_WRITE.setScriptText(
                "redis.call('ZADD', KEYS[1], ARGV[1], ARGV[2]); "
                        + "redis.call('EXPIRE', KEYS[1], ARGV[3]); "
                        + "redis.call('ZREMRANGEBYRANK', KEYS[1], 0, ARGV[4]); "
                        + "return 1;");
    }

    private final StringRedisTemplate redis;
    private final FeedProperties properties;
    private final FeedMetrics metrics;

    public FeedTimeline(StringRedisTemplate redis, FeedProperties properties) {
        this(redis, properties, FeedMetrics.NOOP);
    }

    public FeedTimeline(StringRedisTemplate redis, FeedProperties properties, FeedMetrics metrics) {
        this.redis = redis;
        this.properties = properties;
        this.metrics = metrics == null ? FeedMetrics.NOOP : metrics;
    }

    public boolean shouldPush(int fanCount) {
        return fanCount <= Math.max(0, properties.getCelebrityFanThreshold());
    }

    public void pushToInboxes(List<Long> ownerIds, Long contentId, double score) {
        if (ownerIds == null || ownerIds.isEmpty() || contentId == null) {
            return;
        }
        String member = contentId.toString();
        List<Long> owners = ownerIds.stream().filter(id -> id != null).toList();
        if (owners.isEmpty()) {
            return;
        }
        long start = System.nanoTime();
        boolean ok = false;
        try {
            RedisSerializer<String> serializer = redis.getStringSerializer();
            byte[] rawMember = serializer.serialize(member);
            long ttlSeconds = Math.max(1, properties.getTimelineTtl().toSeconds());
            long trimEnd = -(properties.getMaxInboxSize() + 1);
            redis.executePipelined((RedisCallback<Object>) connection -> {
                for (Long ownerId : owners) {
                    byte[] key = serializer.serialize(properties.getTimelineKeyPrefix() + ownerId);
                    connection.zAdd(key, score, rawMember);
                    connection.expire(key, ttlSeconds);
                    connection.zRemRange(key, 0, trimEnd);
                }
                return null;
            });
            ok = true;
        } catch (Exception e) {
            log.error("[FeedTimeline] push failed contentId={} fans={}", contentId, owners.size(), e);
            metrics.redisError("push");
        } finally {
            metrics.push("inbox", owners.size(), ok, System.nanoTime() - start);
        }
    }

    public void pushToInboxes(List<Long> ownerIds, Long contentId) {
        pushToInboxes(ownerIds, contentId, System.currentTimeMillis());
    }

    /** 作者发件箱：单 Lua（ZADD+EXPIRE+TRIM），1 RTT。 */
    public void writeOutbox(Long authorId, Long contentId, double score) {
        if (authorId == null || contentId == null) {
            return;
        }
        String key = properties.getOutboxKeyPrefix() + authorId;
        long start = System.nanoTime();
        boolean ok = false;
        try {
            long ttl = Math.max(1, properties.getOutboxTtl().toSeconds());
            long trimEnd = -(properties.getMaxOutboxSize() + 1);
            redis.execute(
                    OUTBOX_WRITE,
                    List.of(key),
                    Double.toString(score),
                    contentId.toString(),
                    Long.toString(ttl),
                    Long.toString(trimEnd));
            ok = true;
        } catch (Exception e) {
            log.error("[FeedTimeline] outbox write failed authorId={} contentId={}", authorId, contentId, e);
            metrics.redisError("outbox");
        } finally {
            metrics.push("outbox", 1, ok, System.nanoTime() - start);
        }
    }

    public void writeOutbox(Long authorId, Long contentId) {
        writeOutbox(authorId, contentId, System.currentTimeMillis());
    }

    public FeedScrollPage scroll(Long ownerId, Long maxScore, Integer offset, Integer pageSize) {
        return scrollMerge(ownerId, Collections.emptyList(), maxScore, offset, pageSize);
    }

    /**
     * 推拉混合滚动：收件箱 ∪ 关注大 V 发件箱，按 score 降序去重分页。
     * Redis 侧一次 pipeline 拉取全部候选 ZSET。
     */
    public FeedScrollPage scrollMerge(Long ownerId, List<Long> pullAuthorIds, Long maxScore, Integer offset, Integer pageSize) {
        if (ownerId == null) {
            return FeedScrollPage.builder().contentIds(Collections.emptyList()).minScore(0).nextOffset(0).build();
        }
        double lastMax = maxScore != null ? maxScore : Long.MAX_VALUE;
        int skip = offset != null ? Math.max(0, offset) : 0;
        skip = Math.min(skip, MAX_SCROLL_OFFSET);
        int size = pageSize != null && pageSize > 0 ? pageSize : properties.getDefaultPageSize();
        int fetch = Math.max(size + skip, size) * FETCH_OVERFETCH_FACTOR;

        long start = System.nanoTime();
        Map<Long, Double> merged = new LinkedHashMap<>();
        collectPipelined(ownerId, pullAuthorIds, lastMax, fetch, merged);
        metrics.scroll(merged.size(), System.nanoTime() - start);

        List<Map.Entry<Long, Double>> ranked = new ArrayList<>(merged.entrySet());
        ranked.sort(Comparator
                .<Map.Entry<Long, Double>>comparingDouble(Map.Entry::getValue).reversed()
                .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()));

        List<Map.Entry<Long, Double>> filtered = new ArrayList<>();
        int sameScoreSkipped = 0;
        for (Map.Entry<Long, Double> entry : ranked) {
            long score = entry.getValue().longValue();
            if (score > lastMax) {
                continue;
            }
            if (score == (long) lastMax) {
                if (sameScoreSkipped < skip) {
                    sameScoreSkipped++;
                    continue;
                }
            }
            filtered.add(entry);
            if (filtered.size() >= size) {
                break;
            }
        }

        if (filtered.isEmpty()) {
            return FeedScrollPage.builder().contentIds(Collections.emptyList()).minScore(0).nextOffset(0).build();
        }

        List<Long> ids = new ArrayList<>(filtered.size());
        long minScore = 0;
        int nextOffset = 1;
        for (Map.Entry<Long, Double> entry : filtered) {
            ids.add(entry.getKey());
            long time = entry.getValue().longValue();
            if (time == minScore) {
                nextOffset++;
            } else {
                minScore = time;
                nextOffset = 1;
            }
        }
        return FeedScrollPage.builder().contentIds(ids).minScore(minScore).nextOffset(nextOffset).build();
    }

    private void collectPipelined(Long ownerId, List<Long> pullAuthorIds, double lastMax, int fetch,
                                  Map<Long, Double> merged) {
        List<String> keys = new ArrayList<>();
        keys.add(properties.getTimelineKeyPrefix() + ownerId);
        if (pullAuthorIds != null) {
            for (Long authorId : pullAuthorIds) {
                if (authorId != null) {
                    keys.add(properties.getOutboxKeyPrefix() + authorId);
                }
            }
        }
        try {
            RedisSerializer<String> serializer = redis.getStringSerializer();
            List<Object> raw = redis.executePipelined((RedisCallback<Object>) connection -> {
                for (String key : keys) {
                    connection.zRevRangeByScoreWithScores(
                            serializer.serialize(key), 0D, lastMax, 0L, (long) fetch);
                }
                return null;
            });
            if (raw == null) {
                return;
            }
            for (Object block : raw) {
                absorb(block, merged);
            }
        } catch (Exception e) {
            log.warn("[FeedTimeline] pipeline collect fallback sequential: {}", e.getMessage());
            for (String key : keys) {
                collectSequential(key, lastMax, fetch, merged);
            }
        }
    }

    private void absorb(Object block, Map<Long, Double> merged) {
        if (!(block instanceof Set<?> set) || set.isEmpty()) {
            return;
        }
        for (Object item : set) {
            if (item instanceof ZSetOperations.TypedTuple<?> tuple) {
                Object value = tuple.getValue();
                Double score = tuple.getScore();
                if (value == null || score == null) {
                    continue;
                }
                putMax(merged, Long.valueOf(value.toString()), score);
            } else if (item instanceof Tuple tuple) {
                byte[] v = tuple.getValue();
                if (v == null) {
                    continue;
                }
                putMax(merged, Long.valueOf(new String(v, StandardCharsets.UTF_8)), tuple.getScore());
            }
        }
    }

    private static void putMax(Map<Long, Double> merged, Long id, double score) {
        Double existing = merged.get(id);
        if (existing == null || score > existing) {
            merged.put(id, score);
        }
    }

    private void collectSequential(String key, double lastMax, int fetch, Map<Long, Double> merged) {
        Set<ZSetOperations.TypedTuple<String>> tuples =
                redis.opsForZSet().reverseRangeByScoreWithScores(key, 0, lastMax, 0, fetch);
        if (tuples == null || tuples.isEmpty()) {
            return;
        }
        absorb(tuples, merged);
    }
}
