package com.instancescale.feed.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Feed 基建配置（对齐抖音/小红书：关注流收件箱 + 大 V 发件箱推拉混合 + 点赞态）。
 */
@Data
@ConfigurationProperties(prefix = "instancescale.feed")
public class FeedProperties {

    /** 总开关 */
    private boolean enabled = true;

    /** Feed 收件箱 ZSet key 前缀，最终 key = prefix + ownerId */
    private String timelineKeyPrefix = "instancescale:feed:inbox:";

    /** 作者发件箱（大 V pull）ZSet key 前缀，最终 key = prefix + authorId */
    private String outboxKeyPrefix = "instancescale:feed:outbox:";

    /** 点赞 Set key 前缀，最终 key = prefix + contentId */
    private String likeKeyPrefix = "instancescale:feed:like:";

    /** 收件箱 TTL */
    private Duration timelineTtl = Duration.ofDays(7);

    /** 发件箱 TTL */
    private Duration outboxTtl = Duration.ofDays(30);

    /** 单次滚动拉取默认条数 */
    private int defaultPageSize = 10;

    /** 收件箱最大保留条数（超出 trim） */
    private long maxInboxSize = 1000;

    /** 发件箱最大保留条数 */
    private long maxOutboxSize = 500;

    /**
     * 粉丝数超过该阈值走「只写发件箱、读侧 pull」；否则全量 push 收件箱。
     * 对标抖音大 V 推拉混合，本地演示默认 100。
     */
    private int celebrityFanThreshold = 100;

    /** 点赞 Set TTL，避免热点视频成员无限增长；默认 180 天 */
    private Duration likeTtl = Duration.ofDays(180);
}
