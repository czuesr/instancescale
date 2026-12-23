package com.instancescale.feign.retry;

import feign.Request;
import feign.RetryableException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Feign 重试器：未达上限继续，达到 maxAttempts 后传播异常；clone 隔离计数。
 */
class EnhancedRetryerTest {

    @Test
    void propagatesWhenAttemptsExhausted() {
        EnhancedRetryer retryer = new EnhancedRetryer(1, 1, 1, 1.0, "order");
        RetryableException error = retryable();
        assertThatThrownBy(() -> retryer.continueOrPropagate(error)).isSameAs(error);
        assertThat(retryer.getAttempt()).isEqualTo(1);
    }

    @Test
    void retriesUntilMaxAttempts() {
        EnhancedRetryer retryer = new EnhancedRetryer(3, 1, 1, 1.0, "order");
        RetryableException error = retryable();
        retryer.continueOrPropagate(error);
        retryer.continueOrPropagate(error);
        assertThatThrownBy(() -> retryer.continueOrPropagate(error)).isSameAs(error);
        assertThat(retryer.getAttempt()).isEqualTo(3);
    }

    @Test
    void cloneResetsAttemptCounter() {
        EnhancedRetryer retryer = new EnhancedRetryer(3, 1, 1, 1.0, "order");
        retryer.continueOrPropagate(retryable());
        EnhancedRetryer cloned = (EnhancedRetryer) retryer.clone();
        assertThat(cloned.getAttempt()).isEqualTo(1);
        assertThat(retryer.getAttempt()).isEqualTo(2);
    }

    private static RetryableException retryable() {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://order/api",
                Collections.emptyMap(),
                null,
                StandardCharsets.UTF_8,
                null);
        return new RetryableException(503, "unavailable", Request.HttpMethod.GET, (Long) null, request);
    }
}
