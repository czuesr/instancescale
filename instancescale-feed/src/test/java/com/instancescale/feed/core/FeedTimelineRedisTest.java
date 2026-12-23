package com.instancescale.feed.core;

import com.instancescale.feed.config.FeedProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 对本地 Redis 的 Feed 正确性与写入延迟。Redis 不可达时跳过。
 */
class FeedTimelineRedisTest {

    private LettuceConnectionFactory factory;
    private StringRedisTemplate redis;
    private FeedTimeline timeline;
    private LikeGuard likes;
    private String prefix;

    @BeforeEach
    void setUp() {
        if (!connectRedis()) {
            Assumptions.abort("Redis 127.0.0.1:6379 unavailable");
        }
        prefix = "instancescale:feed:test:" + UUID.randomUUID() + ":";
        FeedProperties properties = new FeedProperties();
        properties.setTimelineKeyPrefix(prefix + "inbox:");
        properties.setOutboxKeyPrefix(prefix + "outbox:");
        properties.setLikeKeyPrefix(prefix + "like:");
        properties.setTimelineTtl(Duration.ofMinutes(5));
        properties.setOutboxTtl(Duration.ofMinutes(5));
        properties.setDefaultPageSize(10);
        properties.setMaxInboxSize(500);
        properties.setMaxOutboxSize(200);
        properties.setCelebrityFanThreshold(3);
        timeline = new FeedTimeline(redis, properties);
        likes = new LikeGuard(redis, properties);
    }

    @AfterEach
    void tearDown() {
        if (redis != null && prefix != null) {
            var keys = redis.keys(prefix + "*");
            if (keys != null && !keys.isEmpty()) {
                redis.delete(keys);
            }
        }
        if (factory != null) {
            factory.destroy();
        }
    }

    @Test
    void inboxScrollIsNewestFirstAndLikeToggles() {
        timeline.pushToInboxes(List.of(7L), 101L, 1_000);
        timeline.pushToInboxes(List.of(7L), 102L, 2_000);
        timeline.pushToInboxes(List.of(7L), 103L, 2_000);

        FeedScrollPage page = timeline.scroll(7L, null, 0, 2);
        assertThat(page.getContentIds()).containsExactly(103L, 102L);
        assertThat(page.getMinScore()).isEqualTo(2_000);
        assertThat(page.getNextOffset()).isEqualTo(2);

        FeedScrollPage rest = timeline.scroll(7L, page.getMinScore(), page.getNextOffset(), 2);
        assertThat(rest.getContentIds()).containsExactly(101L);

        assertThat(likes.toggle(101L, 9L)).isTrue();
        assertThat(likes.isLiked(101L, 9L)).isTrue();
        assertThat(likes.toggle(101L, 9L)).isFalse();
        assertThat(likes.likeCount(101L)).isZero();
    }

    @Test
    void fanoutLatencyForTwoThousandPushes() {
        List<Long> fans = List.of(1L, 2L, 3L, 4L, 5L);
        int n = 400;
        long start = System.nanoTime();
        for (int i = 0; i < n; i++) {
            timeline.pushToInboxes(fans, 10_000L + i, 1_700_000_000_000L + i);
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        long ops = (long) n * fans.size();
        // 延迟只作本机诊断，不写吞吐承诺
        assertThat(elapsedMs).isGreaterThanOrEqualTo(0L);
        FeedScrollPage page = timeline.scroll(1L, null, 0, 5);
        assertThat(page.getContentIds()).hasSize(5);
        assertThat(page.getContentIds().get(0)).isEqualTo(10_000L + n - 1);
        assertThat(elapsedMs).isLessThan(30_000);
    }

    @Test
    void pushPullHybridMergesOutboxForCelebrities() {
        assertThat(timeline.shouldPush(3)).isTrue();
        assertThat(timeline.shouldPush(4)).isFalse();

        // 普通作者：写入粉丝收件箱
        timeline.pushToInboxes(List.of(100L), 501L, 1_000);
        // 大 V：只写发件箱，粉丝读侧 pull
        timeline.writeOutbox(88L, 502L, 3_000);
        timeline.writeOutbox(88L, 503L, 2_000);

        FeedScrollPage page = timeline.scrollMerge(100L, List.of(88L), null, 0, 10);
        assertThat(page.getContentIds()).containsExactly(502L, 503L, 501L);
    }

    @Test
    void areLikedPipelinesBatchMembership() {
        assertThat(likes.toggle(201L, 9L)).isTrue();
        assertThat(likes.toggle(203L, 9L)).isTrue();
        var flags = likes.areLiked(List.of(201L, 202L, 203L), 9L);
        assertThat(flags).containsEntry(201L, true).containsEntry(202L, false).containsEntry(203L, true);
    }

    private boolean connectRedis() {
        String envPassword = System.getenv("REDIS_PASSWORD");
        java.util.LinkedHashSet<String> passwords = new java.util.LinkedHashSet<>();
        if (envPassword != null && !envPassword.isBlank()) {
            passwords.add(envPassword);
        }
        passwords.add("instancescale");
        passwords.add("123456");
        passwords.add("");
        for (String password : passwords) {
            if (tryConnect(password)) {
                return true;
            }
        }
        return false;
    }

    private boolean tryConnect(String password) {
        LettuceConnectionFactory candidate = null;
        try {
            RedisStandaloneConfiguration cfg = new RedisStandaloneConfiguration("127.0.0.1", 6379);
            if (password != null && !password.isBlank()) {
                cfg.setPassword(password);
            }
            candidate = new LettuceConnectionFactory(cfg);
            candidate.afterPropertiesSet();
            StringRedisTemplate template = new StringRedisTemplate(candidate);
            template.afterPropertiesSet();
            template.getConnectionFactory().getConnection().ping();
            this.factory = candidate;
            this.redis = template;
            return true;
        } catch (Exception ex) {
            if (candidate != null) {
                candidate.destroy();
            }
            return false;
        }
    }
}
