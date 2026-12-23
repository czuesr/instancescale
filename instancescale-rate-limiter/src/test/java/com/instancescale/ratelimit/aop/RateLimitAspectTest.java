package com.instancescale.ratelimit.aop;

import com.instancescale.ratelimit.annotation.RateLimit;
import com.instancescale.ratelimit.core.InMemoryRateLimiter;
import com.instancescale.ratelimit.exception.RateLimitExceededException;
import com.instancescale.ratelimit.spi.RateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringJUnitConfig(RateLimitAspectTest.TestApp.class)
class RateLimitAspectTest {

    @Autowired
    private UserService userService;

    @Test
    void allowsWithinLimit_thenBlocksPerKey() {
        assertThat(userService.chat("alice")).isEqualTo("ok");
        assertThatThrownBy(() -> userService.chat("alice"))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessage("手速太快");

        assertThat(userService.chat("bob")).isEqualTo("ok");
    }

    @Test
    void supportsArgumentNameSpel() {
        assertThat(userService.lookup("key-1")).isEqualTo("found");
        assertThatThrownBy(() -> userService.lookup("key-1"))
                .isInstanceOf(RateLimitExceededException.class);
        assertThat(userService.lookup("key-2")).isEqualTo("found");
    }

    @Test
    void evaluatesStringConcatWithoutHash() {
        assertThat(userService.concatKey()).isEqualTo("ok");
        assertThatThrownBy(() -> userService.concatKey())
                .isInstanceOf(RateLimitExceededException.class)
                .extracting(ex -> ((RateLimitExceededException) ex).getKey())
                .isEqualTo("prefix:u1");
    }

    @Test
    void evaluatesTypeReferenceWithoutHash() {
        assertThat(userService.typeKey()).isEqualTo("ok");
        assertThatThrownBy(() -> userService.typeKey())
                .isInstanceOf(RateLimitExceededException.class)
                .extracting(ex -> ((RateLimitExceededException) ex).getKey())
                .isEqualTo("x");
    }

    @Configuration
    @EnableAspectJAutoProxy
    static class TestApp {

        @Bean
        RateLimiter rateLimiter() {
            return new InMemoryRateLimiter();
        }

        @Bean
        RateLimitAspect rateLimitAspect(RateLimiter rateLimiter) {
            return new RateLimitAspect(rateLimiter);
        }

        @Bean
        UserService userService() {
            return new UserService();
        }
    }

    static class UserService {

        @RateLimit(key = "'chat:' + #p0", limit = 1, windowSeconds = 60, message = "手速太快")
        String chat(String userId) {
            return "ok";
        }

        @RateLimit(key = "'lookup:' + #name", limit = 1, windowSeconds = 60, message = "手速太快")
        String lookup(String name) {
            return "found";
        }

        @RateLimit(key = "'prefix:' + 'u1'", limit = 1, windowSeconds = 60, message = "手速太快")
        String concatKey() {
            return "ok";
        }

        @RateLimit(key = "T(java.lang.String).valueOf('x')", limit = 1, windowSeconds = 60, message = "手速太快")
        String typeKey() {
            return "ok";
        }
    }
}