package com.instancescale.monitor.health;

import org.springframework.boot.health.contributor.Health;

/**
 * 业务级健康探测接口（SPI）。
 * <p>
 * 框架不关心业务"怎么探"（AI 模型可达性、向量库可用、下游 Agent 存活等均是业务知识），
 * 只负责把实现了该接口的 Bean 自动汇总进 {@code /actuator/health}，
 * 与 Spring Boot 内建的 Redis/DB 健康检查一起暴露，并联动 instancescale-alert 告警规则。
 * </p>
 * <p>
 * 使用示例：
 * <pre>
 * {@literal @}Component
 * public class AiModelHealthProbe implements HealthProbe {
 *     public String getName() { return "aiModel"; }
 *     public Health probe() {
 *         return client.ping() ? Health.up() : Health.down().withDetail("reason", "timeout").build();
 *     }
 * }
 * </pre>
 * </p>
 *
 * @author InstanceScale
 */
public interface HealthProbe {

    /**
     * 探测器名称（健康报告中的子节点名，如 aiModel / downstream / vectorStore）。
     *
     * @return 探测器唯一名称
     */
    String getName();

    /**
     * 执行探测，返回健康状态。
     *
     * @return {@link Health} 对象，包含状态和详细信息
     */
    Health probe();
}