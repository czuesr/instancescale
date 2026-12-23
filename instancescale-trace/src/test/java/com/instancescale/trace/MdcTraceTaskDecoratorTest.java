package com.instancescale.trace;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class MdcTraceTaskDecoratorTest {

    @AfterEach
    void cleanUp() {
        TraceContext.clear();
    }

    @Test
    void propagatesContextIntoWorkerThreadAndRestoresAfter() throws Exception {
        TraceContext.setCurrent("trace-1", "span-1");
        org.slf4j.MDC.put("requestId", "req-1");

        ExecutorService pool = Executors.newFixedThreadPool(1, r -> {
            Thread t = new Thread(r);
            return t;
        });
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> workerTrace = new AtomicReference<>();
        AtomicReference<String> workerRequestId = new AtomicReference<>();

        MdcTraceTaskDecorator decorator = new MdcTraceTaskDecorator();
        pool.submit(decorator.decorate(() -> {
            workerTrace.set(TraceContext.currentTraceId());
            workerRequestId.set(org.slf4j.MDC.get("requestId"));
            latch.countDown();
        }));

        assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(workerTrace.get()).isEqualTo("trace-1");
        assertThat(workerRequestId.get()).isEqualTo("req-1");

        // 提交线程上下文不受影响
        assertThat(TraceContext.currentTraceId()).isEqualTo("trace-1");
        pool.shutdownNow();
    }

    @Test
    void lacksContext_inMainThread_workerGetsEmptyContext() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> workerTrace = new AtomicReference<>();

        MdcTraceTaskDecorator decorator = new MdcTraceTaskDecorator();
        pool.submit(decorator.decorate(() -> {
            workerTrace.set(TraceContext.currentTraceId());
            latch.countDown();
        }));

        assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(workerTrace.get()).isNull();
        pool.shutdownNow();
    }
}