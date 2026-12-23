package com.instancescale.a2a.client.client;

import com.instancescale.a2a.client.registry.AgentRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrchestratorAgentTest {

    private A2aClient a2aClient;
    private AgentRegistry registry;
    private ChatClient.CallResponseSpec call;

    @BeforeEach
    void setUp() {
        a2aClient = mock(A2aClient.class);
        when(a2aClient.getAgentCard("http://weather")).thenReturn(Map.of(
                "name", "weather",
                "description", "天气",
                "skills", List.of(Map.of("id", "forecast", "name", "预报", "description", "查预报"))
        ));
        registry = new AgentRegistry(a2aClient);
        registry.register("http://weather");
        call = mock(ChatClient.CallResponseSpec.class);
    }

    @Test
    void compactJsonRoutesAndReadsPlainText() {
        when(call.content()).thenReturn("{\"agentName\":\"weather\",\"skillId\":\"forecast\",\"reason\":\"match\"}");
        when(a2aClient.sendTask(eq("http://weather"), anyString(), isNull(), eq("forecast"), anyList()))
                .thenReturn(Map.of("statusMessage", Map.of("text", "晴")));

        assertThat(agent().handle("今天天气")).isEqualTo("晴");
        verify(a2aClient).sendTask(eq("http://weather"), anyString(), isNull(), eq("forecast"),
                eq(List.of(Map.of("messageType", "user", "text", "今天天气"))));
    }

    @Test
    void fencedJsonReadsA2aParts() {
        when(call.content()).thenReturn("""
                说明
                ```json
                {"agentName":"weather","skillId":"forecast","reason":"fenced"}
                ```
                """);
        when(a2aClient.sendTask(anyString(), anyString(), isNull(), anyString(), anyList()))
                .thenReturn(Map.of("statusMessage", Map.of(
                        "parts", List.of(Map.of("type", "text", "text", "多云"))
                )));

        assertThat(agent().handle("明天呢")).isEqualTo("多云");
    }

    @Test
    void nullAgentDoesNotCallDownstream() {
        when(call.content()).thenReturn("{\"agentName\":null,\"skillId\":null,\"reason\":\"没有匹配\"}");

        assertThat(agent().handle("随便")).contains("没有匹配");
        verify(a2aClient, never()).sendTask(anyString(), anyString(), isNull(), anyString(), anyList());
    }

    @Test
    void malformedJsonIsReportedWithoutCallingDownstream() {
        when(call.content()).thenReturn("not-json");

        assertThat(agent().handle("随便")).contains("解析失败");
        verify(a2aClient, never()).sendTask(anyString(), anyString(), isNull(), anyString(), anyList());
    }

    @Test
    void unknownAgentNameIsRejected() {
        when(call.content()).thenReturn("{\"agentName\":\"missing\",\"skillId\":\"x\",\"reason\":\"r\"}");

        assertThat(agent().handle("随便")).contains("Agent 不存在").contains("missing");
        verify(a2aClient, never()).sendTask(anyString(), anyString(), isNull(), anyString(), anyList());
    }

    private OrchestratorAgent agent() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec spec = mock(ChatClient.ChatClientRequestSpec.class);
        when(chatClient.prompt()).thenReturn(spec);
        when(spec.system(anyString())).thenReturn(spec);
        when(spec.user(anyString())).thenReturn(spec);
        when(spec.call()).thenReturn(call);
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(chatClient);
        return new OrchestratorAgent(builder, registry, a2aClient);
    }
}
