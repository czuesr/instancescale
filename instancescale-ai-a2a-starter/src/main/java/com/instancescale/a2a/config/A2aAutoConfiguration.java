package com.instancescale.a2a.config;

import com.instancescale.a2a.controller.A2aController;
import com.instancescale.a2a.controller.AgentCardController;
import com.instancescale.a2a.http.A2aAgentCardClient;
import com.instancescale.a2a.http.A2aHttpClient;
import com.instancescale.a2a.http.RestTemplateA2aHttpClient;
import com.instancescale.a2a.repository.InMemoryTaskRepository;
import com.instancescale.a2a.repository.RedisTaskRepository;
import com.instancescale.a2a.repository.TaskRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.util.ClassUtils;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * A2A 协议自动装配。
 *
 * <p>所有可替换组件均提供默认 Bean，并标注 {@code @ConditionalOnMissingBean}，
 * 应用侧可通过自行声明同类型 Bean 覆盖默认实现。</p>
 *
 * <p>装配流程概述：</p>
 * <ul>
 *   <li>1. 提供默认内存任务仓库，用于 A2A Task 的临时存储与状态查询；</li>
 *   <li>2. 提供默认 RestTemplate（含超时配置），用于 A2A HTTP 通信；</li>
 *   <li>3. 基于 RestTemplate 构建 A2aHttpClient，负责对下游 Agent 的 HTTP 调用；</li>
 *   <li>4. 构建 A2aAgentCardClient，封装 A2A 协议的 JSON-RPC 请求与 Agent Card 拉取；</li>
 *   <li>5. 提供异步任务执行线程池，将 SkillHandler 的同步执行与 HTTP 线程隔离；HTTP 线程仍会等待到超时上限；</li>
 *   <li>6. 导入 A2aController 与 AgentCardController，下游应用不必再扫描 com.instancescale.a2a。</li>
 * </ul>
 *
 * <p>生产环境建议：替换 TaskRepository 为 Redis 实现，替换 RestTemplate 为 WebClient。</p>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "instancescale.ai.a2a", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(A2aProperties.class)
@Import({A2aController.class, AgentCardController.class})
public class A2aAutoConfiguration {

    /**
     * 任务仓库：{@code instancescale.ai.a2a.task-store=redis} 且存在 {@link StringRedisTemplate} 时用 Redis，
     * 否则内存 + TTL。亦可自行声明 {@link TaskRepository} Bean 覆盖。
     */
    @Bean
    @ConditionalOnMissingBean
    public TaskRepository taskRepository(A2aProperties properties,
                                         ObjectProvider<StringRedisTemplate> redisProvider) {
        String mode = properties.getTaskStore() == null ? "memory" : properties.getTaskStore().trim();
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if ("redis".equalsIgnoreCase(mode) && redis != null) {
            return new RedisTaskRepository(redis, properties.getTaskTtl());
        }
        if ("redis".equalsIgnoreCase(mode) && redis == null) {
            // 配置要求 Redis 但容器没有模板时降级，避免启动失败
            return new InMemoryTaskRepository(properties.getTaskTtl());
        }
        return new InMemoryTaskRepository(properties.getTaskTtl());
    }

    /**
     * 默认 RestTemplate：仅在应用未自行声明时生效。
     * 若应用自定义了带超时/连接池的 RestTemplate，此处自动退避。
     * 连接超时 3s，读取超时 15s，适用于 A2A JSON-RPC 调用场景。
     */
    @Bean
    @ConditionalOnMissingBean
    public RestTemplate a2aRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(15000);
        return new RestTemplate(factory);
    }

    /**
     * A2A HTTP 客户端抽象的默认实现。
     * 封装 GET/POST 请求，供 A2aAgentCardClient 调用下游 Agent。
     * 仅在 RestTemplate 可用时创建。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(RestTemplate.class)
    public A2aHttpClient a2aHttpClient(RestTemplate restTemplate) {
        return new RestTemplateA2aHttpClient(restTemplate);
    }

    /**
     * A2A 客户端：封装 JSON-RPC 协议的 tasks/send、tasks/get、tasks/cancel 方法。
     * 编排 Agent 通过此客户端向下游 Agent 发送任务请求。
     */
    @Bean
    @ConditionalOnMissingBean
    public A2aAgentCardClient a2aAgentCardClient(A2aHttpClient a2aHttpClient) {
        return new A2aAgentCardClient(a2aHttpClient);
    }

    /**
     * A2A task 异步执行线程池：Skill 同步逻辑在此线程执行，
     * 配合 {@link A2aController} 的任务超时控制，避免耗时阻断 HTTP 线程池。
     * 核心线程 0，最大线程 8，60s 空闲回收，使用 SynchronousQueue 保证任务及时提交。
     */
    @Bean(destroyMethod = "shutdown")
    public ExecutorService a2aTaskExecutor() {
        return new ThreadPoolExecutor(
                0, 8, 60L, TimeUnit.SECONDS,
                new SynchronousQueue<>(),
                r -> {
                    Thread thread = new Thread(r, "a2a-task-worker");
                    thread.setDaemon(true);
                    return thread;
                }
        );
    }

    @Bean
    @ConditionalOnMissingClass("com.alibaba.nacos.api.naming.NamingService")
    @ConditionalOnProperty(prefix = "instancescale.ai.a2a.nacos", name = "enabled", havingValue = "true")
    public Object a2aNacosClientMissing() {
        if (!ClassUtils.isPresent("com.alibaba.nacos.api.naming.NamingService", getClass().getClassLoader())) {
            throw new IllegalStateException("instancescale.ai.a2a.nacos.enabled=true 需要依赖 com.alibaba.nacos:nacos-client");
        }
        return Boolean.TRUE;
    }
}
