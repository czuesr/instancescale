package com.instancescale.monitor.aspect;

import com.instancescale.monitor.annotation.Monitored;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MonitoredAspectTest {

    private MeterRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
    }

    @Test
    @DisplayName("成功调用：记录耗时 Timer + 成功 Counter，SpEL 标签求值")
    void success_recordsTimerAndCounterWithSpelTags() {
        SampleService proxy = proxy(new SampleService());

        proxy.greet("conv-1");

        Timer timer = registry.find("instancescale.demo.action").timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1);
        assertThat(timer.getId().getTag("id")).isEqualTo("conv-1");
        assertThat(timer.getId().getTag("fixed")).isEqualTo("abc");

        Counter success = registry.find("instancescale.demo.action.calls").tag("outcome", "success").counter();
        assertThat(success).isNotNull();
        assertThat(success.count()).isEqualTo(1);
        assertThat(registry.find("instancescale.demo.action.calls").tag("outcome", "error").counter()).isNull();
    }

    @Test
    @DisplayName("异常调用：Timer 照记，Counter 带 status=error 且异常原样抛出")
    void failure_recordsErrorCounterAndRethrows() {
        SampleService proxy = proxy(new SampleService());

        assertThatThrownBy(() -> proxy.boom(7)).isInstanceOf(IllegalStateException.class);

        Timer timer = registry.find("instancescale.demo.fail").timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1);

        Counter error = registry.find("instancescale.demo.fail.calls").tag("outcome", "error").counter();
        assertThat(error).isNotNull();
        assertThat(error.count()).isEqualTo(1);
        assertThat(error.getId().getTag("id")).isEqualTo("7");
    }

    @Test
    @DisplayName("未指定指标名：自动使用 类名.方法名")
    void defaultName_usesClassNameAndMethod() {
        SampleService proxy = proxy(new SampleService());

        proxy.auto();

        assertThat(registry.find("instancescale.SampleService.auto").timer()).isNotNull();
    }

    @Test
    @DisplayName("countFailures=false 时不记录错误计数")
    void countFailuresDisabled_skipsErrorCounter() {
        SampleService proxy = proxy(new SampleService());

        assertThatThrownBy(() -> proxy.silent()).isInstanceOf(IllegalArgumentException.class);

        assertThat(registry.find("instancescale.demo.silent.calls").counter()).isNull();
        assertThat(registry.find("instancescale.demo.silent.calls").tag("outcome", "error").counter()).isNull();
        assertThat(registry.find("instancescale.demo.silent").timer()).isNotNull();
    }

    private SampleService proxy(SampleService target) {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.addAspect(new MonitoredAspect(registry, "instancescale"));
        return factory.getProxy();
    }

    public static class SampleService {

        @Monitored(value = "demo.action", tags = {"id=#{p0}", "fixed=abc"})
        String greet(String id) {
            return "hello " + id;
        }

        @Monitored(value = "demo.fail", tags = {"id=#{p0}"})
        void boom(int id) {
            throw new IllegalStateException("boom " + id);
        }

        @Monitored(tags = {"x=1"})
        void auto() {
        }

        @Monitored(value = "demo.silent", countFailures = false)
        void silent() {
            throw new IllegalArgumentException("no counter");
        }
    }
}