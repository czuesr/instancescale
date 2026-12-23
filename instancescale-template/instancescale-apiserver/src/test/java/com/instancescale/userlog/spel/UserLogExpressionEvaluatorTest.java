package com.instancescale.userlog.spel;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserLogExpressionEvaluatorTest {

    @Test
    void plainChineseIsNotSpel() {
        assertThat(UserLogExpressionEvaluator.looksLikeSpel("修改用户信息")).isFalse();
    }

    @Test
    void hashExpressionIsSpel() {
        assertThat(UserLogExpressionEvaluator.looksLikeSpel("#result != null")).isTrue();
    }
}
