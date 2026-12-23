package com.instancescale.feign.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 空值兜底默认关闭，避免远程失败被静默吞掉。
 */
class FeignEnhancePropertiesTest {

    @Test
    void nullFallbackDisabledByDefault() {
        FeignEnhanceProperties properties = new FeignEnhanceProperties();
        assertThat(properties.getNullFallback().isEnabled()).isFalse();
        assertThat(properties.isEnabled()).isTrue();
    }
}
