package com.instancescale.template.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LikeQueriesTest {

    @Test
    void escapesWildcards() {
        assertThat(LikeQueries.escape("a%b_c\\d")).isEqualTo("a\\%b\\_c\\\\d");
    }

    @Test
    void keepsPlainText() {
        assertThat(LikeQueries.escape("Demo Tee")).isEqualTo("Demo Tee");
    }
}
