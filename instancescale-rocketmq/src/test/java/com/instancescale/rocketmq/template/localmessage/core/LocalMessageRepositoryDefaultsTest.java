package com.instancescale.rocketmq.template.localmessage.core;

import com.instancescale.rocketmq.enums.LocalMessageStatusEnum;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

class LocalMessageRepositoryDefaultsTest {

    private final LocalMessageRepository repository = mock(
            LocalMessageRepository.class, withSettings().defaultAnswer(invocation -> {
                if (invocation.getMethod().isDefault()) {
                    return invocation.callRealMethod();
                }
                return null;
            }));

    @Test
    void claimForSendDefaultsToFalse() {
        assertThat(repository.claimForSend("m1", "topic")).isFalse();
    }

    @Test
    void compareAndSetStatusDefaultsToFalse() {
        assertThat(repository.compareAndSetStatus(
                "m1", "topic",
                LocalMessageStatusEnum.SENDING, LocalMessageStatusEnum.FAILED, "err")).isFalse();
    }

    @Test
    void rescheduleSendingDefaultsToFalse() {
        assertThat(repository.rescheduleSending(null)).isFalse();
    }
}
