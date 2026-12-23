package com.instancescale.rocketmq.config;

import org.apache.rocketmq.remoting.exception.RemotingConnectException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 发送失败分类：网络瞬态可重试，业务/格式错误不可重试。
 */
class RocketMQSendFailureClassifierTest {

    @Test
    void remotingAndIoAreTransient() {
        assertThat(RocketMQSendFailureClassifier.isTransientNetwork(
                new RemotingConnectException("broker"))).isTrue();
        assertThat(RocketMQSendFailureClassifier.isTransientNetwork(
                new ConnectException("connection refused"))).isTrue();
        assertThat(RocketMQSendFailureClassifier.isTransientNetwork(
                new SocketTimeoutException("timeout"))).isTrue();
        assertThat(RocketMQSendFailureClassifier.isTransientNetwork(
                new IOException("broken pipe"))).isTrue();
    }

    @Test
    void nestedCauseIsInspected() {
        RuntimeException wrapped = new RuntimeException("send failed",
                new ConnectException("connection reset"));
        assertThat(RocketMQSendFailureClassifier.isTransientNetwork(wrapped)).isTrue();
    }

    @Test
    void keywordFallbackOnMessage() {
        assertThat(RocketMQSendFailureClassifier.isTransientNetwork(
                new IllegalStateException("channel closed"))).isTrue();
    }

    @Test
    void businessErrorsAreNotTransient() {
        assertThat(RocketMQSendFailureClassifier.isTransientNetwork(
                new IllegalArgumentException("invalid message body"))).isFalse();
        assertThat(RocketMQSendFailureClassifier.isTransientNetwork(
                new NullPointerException("payload"))).isFalse();
    }
}
