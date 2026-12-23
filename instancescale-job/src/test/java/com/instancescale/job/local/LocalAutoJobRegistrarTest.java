package com.instancescale.job.local;

import com.instancescale.job.annotation.AutoJob;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.Trigger;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LocalAutoJobRegistrarTest {

    @Test
    void skippedGuardRecordsSkippedMetricAndDoesNotRunHandler() {
        AtomicReference<Runnable> scheduled = new AtomicReference<>();
        TaskScheduler scheduler = mock(TaskScheduler.class);
        when(scheduler.schedule(any(Runnable.class), any(Trigger.class))).thenAnswer(invocation -> {
            scheduled.set(invocation.getArgument(0));
            return mock(ScheduledFuture.class);
        });

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        LocalJobGuard skipping = (handler, task) -> false;
        LocalAutoJobRegistrar registrar = new LocalAutoJobRegistrar(scheduler, skipping, registry);
        SampleJob job = new SampleJob();
        registrar.registerBean(job, "sampleJob");

        scheduled.get().run();

        assertThat(job.runs.get()).isZero();
        assertThat(registry.counter("instancescale.job.executions", "handler", "sample", "status", "skipped").count())
                .isEqualTo(1.0);
    }

    static class SampleJob {
        final AtomicInteger runs = new AtomicInteger();

        @AutoJob(jobHandler = "sample", cron = "0 0 * * * ?")
        public void run() {
            runs.incrementAndGet();
        }
    }
}
