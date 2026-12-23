package com.instancescale.model.api.response;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PageResponseTest {

    @Test
    void fullConstructorFillsStartAndEndIndex() {
        PageResponse<String> page = new PageResponse<>(2, 10, 21, 3, List.of("a", "b"));
        assertThat(page.getStartIndex()).isEqualTo(11);
        assertThat(page.getEndIndex()).isEqualTo(12);
        assertThat(page.getResult()).containsExactly("a", "b");
    }

    @Test
    void emptyPageUsesZeroIndexes() {
        PageResponse<String> page = new PageResponse<>(1, 10, 0, 0, List.of());
        assertThat(page.getStartIndex()).isZero();
        assertThat(page.getEndIndex()).isZero();
    }
}
