package com.instancescale.feed.core;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Feed 滚动分页结果（score 递减，同 score 用 offset 去重）。
 */
@Data
@Builder
public class FeedScrollPage {

    private List<Long> contentIds;
    private long minScore;
    private int nextOffset;
}
