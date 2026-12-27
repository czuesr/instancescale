package com.instancescale.rocketmq.template.localmessage.task;

import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.producer.MessageProducer;
import com.instancescale.rocketmq.enums.LocalMessageStatusEnum;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageFailedHandler;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageRepository;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageSerializer;
import com.instancescale.rocketmq.template.localmessage.entity.LocalMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocalMessageRelayTaskTest {

    @Test
    void sendFailureReschedulesWithCasInsteadOfUnconditionalUpdate() throws Exception {
        LocalMessageRepository repository = mock(LocalMessageRepository.class);
        MessageProducer producer = mock(MessageProducer.class);
        LocalMessageSerializer serializer = mock(LocalMessageSerializer.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<LocalMessageFailedHandler> failedHandlers = mock(ObjectProvider.class);
        when(failedHandlers.orderedStream()).thenReturn(Stream.empty());

        LocalMessage message = LocalMessage.builder()
                .messageId("m1")
                .topic("orders")
                .tag("create")
                .businessKey("b1")
                .messageBody("\"payload\"")
                .bodyClassName(String.class.getName())
                .status(LocalMessageStatusEnum.PENDING)
                .retryCount(0)
                .maxRetries(3)
                .build();
        when(repository.findPendingMessages(anyInt(), any(OffsetDateTime.class))).thenReturn(List.of(message));
        when(repository.claimForSend("m1", "orders")).thenReturn(true);
        when(serializer.deserialize(anyString(), eq(String.class))).thenReturn("payload");
        when(producer.send(eq("orders"), eq("create"), any(MQMessage.class)))
                .thenThrow(new IllegalStateException("broker-down"));
        when(repository.rescheduleSending(message)).thenReturn(true);

        new LocalMessageRelayTask(repository, producer, serializer, failedHandlers).relayPendingMessages();

        verify(repository).rescheduleSending(message);
        verify(repository, never()).updateByMessageId(any());
        verify(repository, never()).compareAndSetStatus(any(), any(), any(), any(), any());
    }
}
