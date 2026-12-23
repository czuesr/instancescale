package com.instancescale.a2a.controller;

import com.instancescale.a2a.config.A2aProperties;
import com.instancescale.a2a.model.AgentCard;
import com.instancescale.a2a.model.JsonRpcRequest;
import com.instancescale.a2a.model.JsonRpcResponse;
import com.instancescale.a2a.model.Task;
import com.instancescale.a2a.model.TaskState;
import com.instancescale.a2a.repository.InMemoryTaskRepository;
import com.instancescale.a2a.repository.TaskRepository;
import com.instancescale.a2a.skill.SkillHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

class A2aProtocolTest {

    private ExecutorService executor;
    private TaskRepository repository;
    private A2aController controller;

    @BeforeEach
    void setUp() {
        executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "a2a-test");
            thread.setDaemon(true);
            return thread;
        });
        repository = new InMemoryTaskRepository(Duration.ofMinutes(5));
        A2aProperties properties = new A2aProperties();
        properties.setTaskTimeout(Duration.ofMillis(200));
        controller = new A2aController(List.of(new EchoHandler(), new SlowHandler()), repository, executor, properties);
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void unknownMethodReturns32601() {
        JsonRpcResponse response = controller.handle(new JsonRpcRequest("2.0", "tasks/nope", Map.of(), "r1"));

        assertThat(response.getError().getCode()).isEqualTo(-32601);
        assertThat(response.getId()).isEqualTo("r1");
    }

    @Test
    void sendRoutesBySkillIdAndReadsSpringMessageType() {
        Map<String, Object> params = new HashMap<>();
        params.put("id", "t1");
        params.put("sessionId", "42");
        params.put("skillId", "echo");
        params.put("history", List.of(Map.of("messageType", "USER", "text", "hello")));

        JsonRpcResponse response = controller.handle(new JsonRpcRequest("2.0", "tasks/send", params, "r2"));

        Task task = (Task) response.getResult();
        assertThat(task.state()).isEqualTo(TaskState.COMPLETED);
        assertThat(task.sessionId()).isEqualTo(42L);
        assertThat(((AssistantMessage) task.statusMessage()).getText()).isEqualTo("echo:hello");
        assertThat(repository.findById("t1").state()).isEqualTo(TaskState.COMPLETED);
    }

    @Test
    void nonNumericSessionIdDoesNotFailTheTask() {
        Map<String, Object> params = new HashMap<>();
        params.put("id", "t-session");
        params.put("sessionId", "not-a-number");
        params.put("skillId", "echo");
        params.put("history", List.of(Map.of("text", "ping")));

        JsonRpcResponse response = controller.handle(new JsonRpcRequest("2.0", "tasks/send", params, "r3"));

        Task task = (Task) response.getResult();
        assertThat(response.getError()).isNull();
        assertThat(task.sessionId()).isNull();
        assertThat(((AssistantMessage) task.statusMessage()).getText()).isEqualTo("echo:ping");
    }

    @Test
    void unknownSkillIsStoredAsFailed() {
        Map<String, Object> params = new HashMap<>();
        params.put("id", "t-missing");
        params.put("skillId", "no-such-skill");
        params.put("history", List.of());

        JsonRpcResponse response = controller.handle(new JsonRpcRequest("2.0", "tasks/send", params, "r4"));

        assertThat(response.getError().getCode()).isEqualTo(-32602);
        assertThat(response.getError().getMessage()).contains("no-such-skill");
        assertThat(repository.findById("t-missing").state()).isEqualTo(TaskState.FAILED);
    }

    @Test
    void getAndCancelUseStoredTask() {
        repository.save(new Task("t-get", 1L, TaskState.WORKING, null, Instant.now().toString(), List.of(), List.of(), Map.of()));

        JsonRpcResponse missing = controller.handle(new JsonRpcRequest("2.0", "tasks/get", Map.of("id", "absent"), "r5"));
        JsonRpcResponse found = controller.handle(new JsonRpcRequest("2.0", "tasks/get", Map.of("id", "t-get"), "r6"));
        JsonRpcResponse canceled = controller.handle(new JsonRpcRequest("2.0", "tasks/cancel", Map.of("id", "t-get"), "r7"));

        assertThat(missing.getError().getCode()).isEqualTo(-32602);
        assertThat(((Task) found.getResult()).state()).isEqualTo(TaskState.WORKING);
        assertThat(((Task) canceled.getResult()).state()).isEqualTo(TaskState.CANCELED);
        assertThat(repository.findById("t-get").state()).isEqualTo(TaskState.CANCELED);
    }

    @Test
    void timeoutMarksTaskFailed() {
        Map<String, Object> params = new HashMap<>();
        params.put("id", "t-slow");
        params.put("skillId", "slow");
        params.put("history", List.of());

        JsonRpcResponse response = controller.handle(new JsonRpcRequest("2.0", "tasks/send", params, "r8"));

        Task task = (Task) response.getResult();
        assertThat(task.state()).isEqualTo(TaskState.FAILED);
        assertThat(task.metadata()).containsEntry("timeout", true);
        assertThat(repository.findById("t-slow").state()).isEqualTo(TaskState.FAILED);
    }

    @Test
    void agentCardListsSkillHandlers() {
        A2aProperties properties = new A2aProperties();
        properties.setName("echo-agent");
        properties.setDescription("回声");
        properties.setUrl("http://localhost:8081");

        AgentCard card = new AgentCardController(properties, List.of(new EchoHandler())).agentCard();

        assertThat(card.getName()).isEqualTo("echo-agent");
        assertThat(card.getUrl()).isEqualTo("http://localhost:8081");
        assertThat(card.getSkills()).singleElement().satisfies(skill -> {
            assertThat(skill.getId()).isEqualTo("echo");
            assertThat(skill.getName()).isEqualTo("回声");
        });
    }

    static final class EchoHandler implements SkillHandler {
        @Override
        public String skillId() {
            return "echo";
        }

        @Override
        public String skillName() {
            return "回声";
        }

        @Override
        public Task handle(String taskId, Long sessionId, List<Message> history) {
            String text = history.stream()
                    .filter(UserMessage.class::isInstance)
                    .map(message -> ((UserMessage) message).getText())
                    .findFirst()
                    .orElse("");
            return new Task(taskId, sessionId, TaskState.COMPLETED, new AssistantMessage("echo:" + text),
                    Instant.now().toString(), history, List.of(), Map.of());
        }
    }

    static final class SlowHandler implements SkillHandler {
        @Override
        public String skillId() {
            return "slow";
        }

        @Override
        public Task handle(String taskId, Long sessionId, List<Message> history) {
            try {
                Thread.sleep(5_000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            return new Task(taskId, sessionId, TaskState.COMPLETED, new AssistantMessage("late"),
                    Instant.now().toString(), history, List.of(), Map.of());
        }
    }
}
