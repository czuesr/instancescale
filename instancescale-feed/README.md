# instancescale-feed

关注流的 Redis 原语：普通作者 **push** 进粉丝收件箱，大 V 只写自己的发件箱，读路径再 **pull** 合并。点赞态用 Set + Lua，避免先查再改的竞态；点赞 Set 带 `likeTtl`（默认 180 天）。容器里有 `MeterRegistry` 时记录 push / scroll / like / redis.errors。

坐标：`io.instancescale:instancescale-feed:1.0-SNAPSHOT`。这是**业务模块**，不进入默认反应堆；构建用 `mvn -Pbusiness install` 或 `-Pall`。配置前缀 `instancescale.feed`，默认开启。需要容器里已有 `StringRedisTemplate`。

## 类

| 类 | 路径 | 作用 |
|---|---|---|
| `FeedTimeline` | `src/main/java/com/instancescale/feed/core/FeedTimeline.java` | 收件箱、发件箱、滚动合并 |
| `LikeGuard` | `src/main/java/com/instancescale/feed/core/LikeGuard.java` | 点赞 toggle 与批量 `SISMEMBER` |
| `FeedMetrics` | `src/main/java/com/instancescale/feed/core/FeedMetrics.java` | push / scroll / like / redis.errors；无 Registry 时 `NOOP` |
| `FeedScrollPage` | 同包 | `contentIds` / `minScore` / `nextOffset` |
| `FeedProperties` | `src/main/java/com/instancescale/feed/config/FeedProperties.java` | 键前缀、TTL、页大小、大 V 阈值、`likeTtl` |
| `FeedAutoConfiguration` | `.../config/FeedAutoConfiguration.java` | 注册时间线、点赞守卫和 `FeedMetrics` |

## 键与默认值

| 键 | 默认前缀 | 结构 |
|---|---|---|
| 收件箱 | `instancescale:feed:inbox:` + ownerId | ZSET，TTL 7 天，最多 1000 条 |
| 发件箱 | `instancescale:feed:outbox:` + authorId | ZSET，TTL 30 天，最多 500 条 |
| 点赞 | `instancescale:feed:like:` + contentId | SET，member 为 userId；`likeTtl` 默认 180 天 |

`celebrityFanThreshold` 默认 **100**。`shouldPush(fanCount)` 在粉丝数不超过阈值时返回 true。Starter 不维护粉丝关系，调用方传入 ownerId 列表。

`likeTtl` 对应 `instancescale.feed.like-ttl`，默认 `180d`，写在点赞 Set 上，避免热点内容的成员集合一直增长。

## 指标

`FeedAutoConfiguration` 在能拿到 `MeterRegistry` 时注册 `FeedMetrics`，否则使用 `FeedMetrics.NOOP`（记录方法直接返回）。

| 指标 | 类型 | 说明 |
|---|---|---|
| `instancescale.feed.push` | Timer | 写路径耗时。tag：`kind`、`outcome`（ok / error） |
| `instancescale.feed.push.fans` | Summary | 本次 push 的粉丝数 |
| `instancescale.feed.scroll` | Timer | `scrollMerge` 耗时 |
| `instancescale.feed.scroll.candidates` | Summary | 归并前候选条数 |
| `instancescale.feed.like` | Counter | tag：`action`（like / unlike） |
| `instancescale.feed.redis.errors` | Counter | Redis 失败。tag：`op` |

## 调用方约定

写：

- 普通作者：`pushToInboxes(ownerIds, contentId, score)`，一次 pipeline。
- 大 V：`writeOutbox(authorId, contentId, score)`，一条 Lua（`ZADD` + `EXPIRE` + 按 rank 裁剪）。

读：

```text
pullAuthorIds = 关注列表 ∩ 大 V        // 业务自己做，建议 SINTER，1 RTT
page = feedTimeline.scrollMerge(userId, pullAuthorIds, max, offset, pageSize)
```

`scrollMerge` 对收件箱和每个发件箱 **一次 pipeline** 取候选，再在进程内按 score 降序去重。同分用 `offset` 跳过，`offset` 最大 500。空结果的 `minScore` / `nextOffset` 为 0。

点赞：`toggle` 返回 true 表示本次变为已赞。列表用 `areLiked(contentIds, userId)`，一次 pipeline。单条 `isLiked` 只给非列表场景。

## 失败语义

Redis 异常时写路径打 error 日志并返回，不抛到业务事务里（避免发帖事务被时间线拖垮）。`areLiked` 在 pipeline 失败时退回逐条 `SISMEMBER`。正确性以 Redis 为准；本模块没有本地缓存。

更完整的 RTT 表见仓库根目录 [HOTPATH.md](../HOTPATH.md)。
