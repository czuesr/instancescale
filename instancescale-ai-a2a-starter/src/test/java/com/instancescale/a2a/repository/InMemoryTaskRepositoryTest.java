package com.instancescale.a2a.repository;

import com.instancescale.a2a.model.Task;
import com.instancescale.a2a.model.TaskState;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryTaskRepositoryTest {

    @Test
    void saveAndFindRoundTrip() {
        InMemoryTaskRepository repository = new InMemoryTaskRepository(Duration.ofMinutes(5));
        repository.save(task("t1", TaskState.SUBMITTED));
        repository.save(task("t1", TaskState.COMPLETED));

        assertThat(repository.findById("t1").state()).isEqualTo(TaskState.COMPLETED);
        assertThat(repository.findById("missing")).isNull();
        assertThat(repository.findById(null)).isNull();
    }

    @Test
    void nullTaskIsIgnored() {
        InMemoryTaskRepository repository = new InMemoryTaskRepository(Duration.ofMinutes(5));
        repository.save(null);
        repository.save(new Task(null, 1L, TaskState.SUBMITTED, null, Instant.now().toString(), List.of(), List.of(), Map.of()));

        assertThat(repository.findById(null)).isNull();
    }

    @Test
    void expiredTaskIsInvisible() throws Exception {
        InMemoryTaskRepository repository = new InMemoryTaskRepository(Duration.ofMillis(20));
        repository.save(task("old", TaskState.WORKING));

        Thread.sleep(40);

        assertThat(repository.findById("old")).isNull();
    }

    private static Task task(String id, TaskState state) {
        return new Task(id, 1L, state, null, Instant.now().toString(), List.of(), List.of(), Map.of());
    }
}
