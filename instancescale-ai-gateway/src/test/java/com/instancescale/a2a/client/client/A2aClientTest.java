package com.instancescale.a2a.client.client;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class A2aClientTest {

    @Test
    void getAgentCardStripsTrailingSlash() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo("http://agent/.well-known/agent.json"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"name\":\"weather\"}", MediaType.APPLICATION_JSON));

        Map<String, Object> card = new A2aClient(restTemplate).getAgentCard("http://agent/");

        assertThat(card).containsEntry("name", "weather");
        server.verify();
    }

    @Test
    void sendTaskPostsJsonRpcAndReturnsResult() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo("http://agent/"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"method\":\"tasks/send\"")))
                .andExpect(content().string(containsString("\"messageType\":\"user\"")))
                .andExpect(content().string(containsString("\"sessionId\":7")))
                .andRespond(withSuccess("{\"result\":{\"statusMessage\":{\"text\":\"ok\"}}}", MediaType.APPLICATION_JSON));

        Map<String, Object> result = new A2aClient(restTemplate).sendTask(
                "http://agent", "t1", 7L, "echo", List.of(Map.of("messageType", "user", "text", "hi")));

        @SuppressWarnings("unchecked")
        Map<String, Object> status = (Map<String, Object>) result.get("statusMessage");
        assertThat(status).containsEntry("text", "ok");
        server.verify();
    }

    @Test
    void jsonRpcErrorBecomesRuntimeException() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo("http://agent/"))
                .andRespond(withSuccess("{\"error\":{\"code\":-32602,\"message\":\"unknown skill\"}}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> new A2aClient(restTemplate).getTask("http://agent", "missing"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("unknown skill");
    }
}
