package com.instancescale.template.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OrderStatusEnumTest {

    @Test
    void acceptsKnownStatus() {
        assertThat(OrderStatusEnum.isValid(1)).isTrue();
        assertThat(OrderStatusEnum.fromCode(5).getDesc()).isEqualTo("已取消");
    }

    @Test
    void rejectsUnknownStatus() {
        assertThat(OrderStatusEnum.isValid(9)).isFalse();
        assertThat(OrderStatusEnum.fromCode(null)).isNull();
    }
}
