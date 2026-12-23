package com.instancescale.template.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 应用启动后执行的任务。
 * <p>
 * 可用于初始化缓存、加载配置等。
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StartupRunner implements CommandLineRunner {

    private final Environment environment;

    @Override
    public void run(String... args) {
        String[] profiles = environment.getActiveProfiles();
        log.info("应用启动完成，环境: {}", profiles.length == 0 ? "default" : String.join(",", profiles));
    }
}
