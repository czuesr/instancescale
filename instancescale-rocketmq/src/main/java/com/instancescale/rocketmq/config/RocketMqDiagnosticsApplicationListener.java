package com.instancescale.rocketmq.config;

import com.instancescale.rocketmq.core.producer.BatchMessageProducer;
import com.instancescale.rocketmq.core.producer.MessageProducer;
import com.instancescale.rocketmq.core.producer.TransactionalMessageProducer;
import com.instancescale.rocketmq.template.MQTemplate;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.consumer.DefaultLitePullConsumer;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * RocketMQ 启动诊断监听器
 * <p>
 * 监听 ApplicationReadyEvent 和 ApplicationFailedEvent，在应用启动完成或失败时
 * 输出 RocketMQ 相关 Bean 的诊断信息，帮助快速定位配置问题。
 * </p>
 *
 * <p>诊断内容：
 * <ul>
 *   <li>rocketmq.name-server 和 rocketmq.producer.group 配置值</li>
 *   <li>DefaultMQProducer、RocketMQTemplate 等官方 Bean 是否存在</li>
 *   <li>MessageProducer、TransactionalMessageProducer 等 instancescale Bean 是否存在</li>
 *   <li>根据 Bean 存在情况推断配置问题并给出修复建议</li>
 * </ul>
 * </p>
 *
 * <p>可通过 instancescale.rocketmq.startup-bean-diagnostics-enabled=false 关闭诊断输出。</p>
 */
public class RocketMqDiagnosticsApplicationListener implements ApplicationListener<ApplicationEvent> {
    private static final Logger log = LoggerFactory.getLogger(RocketMqDiagnosticsApplicationListener.class);

    /**
     * 处理应用事件
     * <p>
     * 监听 ApplicationReadyEvent 和 ApplicationFailedEvent，
     * 在应用启动完成或失败时输出 RocketMQ 相关 Bean 的诊断信息。
     * </p>
     *
     * <p>触发时机：
     * <ul>
     *   <li>ApplicationReadyEvent - 应用启动完成后</li>
     *   <li>ApplicationFailedEvent - 应用启动失败时</li>
     * </ul>
     * </p>
     *
     * <p>诊断内容：
     * <ul>
     *   <li>rocketmq.name-server 和 rocketmq.producer.group 配置值</li>
     *   <li>DefaultMQProducer、RocketMQTemplate 等官方 Bean 是否存在</li>
     *   <li>MessageProducer、TransactionalMessageProducer 等 instancescale Bean 是否存在</li>
     *   <li>根据 Bean 存在情况推断配置问题并给出修复建议</li>
     * </ul>
     * </p>
     */
    @Override
    public void onApplicationEvent(ApplicationEvent event) {
        if (event instanceof ApplicationReadyEvent ready) {
            report(ready.getApplicationContext(), ready.getApplicationContext().getEnvironment(),
                    "ApplicationReadyEvent");
        } else if (event instanceof ApplicationFailedEvent failed) {
            ApplicationContext ctx = failed.getApplicationContext();
            Environment env = null;
            try {
                env = ctx != null ? ctx.getEnvironment() : null;
            } catch (RuntimeException ex) {
                log.debug("[MQ-DIAG] 读取 Environment 失败", ex);
            }
            try {
                report(ctx, env, "ApplicationFailedEvent");
            } catch (RuntimeException ex) {
                emitLine("[MQ-DIAG] ApplicationFailedEvent 枚举 Bean 异常: " + ex);
            }
            if (ctx == null) {
                emitLine("[MQ-DIAG] ApplicationContext 为空, 无法枚举 Bean, 根因见下方异常栈。");
                Throwable ex = failed.getException();
                if (ex != null) {
                    emitLine("[MQ-DIAG] failure: " + ex.getClass().getName() + ": " + ex.getMessage());
                }
            }
        }
    }

    /**
     * 输出诊断报告
     * <p>收集所有 MQ 相关 Bean 信息并输出到日志和 stderr。</p>
     *
     * @param ctx   Spring 应用上下文
     * @param env   环境配置
     * @param phase 事件阶段标识
     */
    private static void report(ApplicationContext ctx, Environment env, String phase) {
        if (ctx != null && env != null) {
            String enabled = env.getProperty("instancescale.rocketmq.startup-bean-diagnostics-enabled", "true");
            if ("false".equalsIgnoreCase(enabled)) {
                return;
            }
        }
        if (ctx == null || env == null) {
            return;
        }
        // 收集配置信息
        String nameServer = env.getProperty("rocketmq.name-server");
        String producerGroup = env.getProperty("rocketmq.producer.group");
        // 枚举所有 MQ 相关 Bean
        String[] producerNames = ctx.getBeanNamesForType(DefaultMQProducer.class);
        String[] rocketTemplateNames = ctx.getBeanNamesForType(RocketMQTemplate.class);
        String[] pullConsumerNames = ctx.getBeanNamesForType(DefaultLitePullConsumer.class);
        String[] messageProducerNames = ctx.getBeanNamesForType(MessageProducer.class);
        String[] txProducerNames = ctx.getBeanNamesForType(TransactionalMessageProducer.class);
        String[] batchProducerNames = ctx.getBeanNamesForType(BatchMessageProducer.class);
        String[] mqTemplateNames = ctx.getBeanNamesForType(MQTemplate.class);
        // 输出诊断报告
        String header = "[MQ-DIAG] ========== RocketMQ / instancescale MQ Bean 诊断 (" + phase + ") ==========";
        emitLine(header);
        emitLine("[MQ-DIAG] 配置: rocketmq.name-server = " + (nameServer == null || nameServer.isBlank() ? "(空或未配置)" : nameServer));
        emitLine("[MQ-DIAG] 配置: rocketmq.producer.group = " + (producerGroup == null || producerGroup.isBlank() ? "(空或未配置)" : producerGroup));
        emitLine("[MQ-DIAG] Bean: DefaultMQProducer (官方) -> " + producerNames.length + " 个: " + formatNames(producerNames));
        emitLine("[MQ-DIAG] Bean: DefaultLitePullConsumer (官方 Pull) -> " + pullConsumerNames.length + " 个: " + formatNames(pullConsumerNames));
        emitLine("[MQ-DIAG] Bean: RocketMQTemplate (官方) -> " + rocketTemplateNames.length + " 个: " + formatNames(rocketTemplateNames));
        emitLine("[MQ-DIAG] Bean: MessageProducer (instancescale) -> " + messageProducerNames.length + " 个: " + formatNames(messageProducerNames));
        emitLine("[MQ-DIAG] Bean: TransactionalMessageProducer (instancescale) -> " + txProducerNames.length + " 个: " + formatNames(txProducerNames));
        emitLine("[MQ-DIAG] Bean: BatchMessageProducer (instancescale) -> " + batchProducerNames.length + " 个: " + formatNames(batchProducerNames));
        emitLine("[MQ-DIAG] Bean: MQTemplate (instancescale) -> " + mqTemplateNames.length + " 个: " + formatNames(mqTemplateNames));
        emitLine("[MQ-DIAG] 推断: " + inferHint(nameServer, producerGroup, producerNames.length, rocketTemplateNames.length, messageProducerNames.length, txProducerNames.length, batchProducerNames.length, mqTemplateNames.length));
        emitLine("[MQ-DIAG] 说明: RocketMQTemplate 由 " + RocketMQAutoConfiguration.class.getSimpleName() + " 创建, 需 DefaultMQProducer 或 DefaultLitePullConsumer, " +
                "instancescale 的 MessageProducer 等依赖 RocketMQTemplate, 第三方类 Producer 可独立。");
        emitLine("[MQ-DIAG] ========== 诊断结束 ==========");
    }

    private static void emitLine(String line) {
        // 诊断只走 SLF4J，避免 System.err 绕过日志采集
        log.info(line);
    }

    private static String formatNames(String[] names) {
        if (names.length == 0) {
            return "-";
        }
        return Arrays.stream(names).collect(Collectors.joining(", "));
    }

    /**
     * 根据 Bean 存在情况推断配置问题并给出修复建议
     *
     * @return 诊断提示信息
     */
    private static String inferHint(String nameServer, String producerGroup, int defaultProducerCount, int rocketTemplateCount, int msgProducerCount,
                                    int txProducerCount, int batchProducerCount, int mqTemplateCount) {
        boolean groupOk = producerGroup != null && !producerGroup.isBlank();
        boolean nsOk = nameServer != null && !nameServer.isBlank();
        if (!nsOk) {
            return "rocketmq.name-server 未配置或为空, 官方不会创建 DefaultMQProducer / RocketMQTemplate。";
        }
        if (!groupOk) {
            return "rocketmq.producer.group 未配置或为空, 官方 @ConditionalOnProperty 要求 name-server 与 " +
                    "producer.group 同时存在才会创建 DefaultMQProducer, 进而无 RocketMQTemplate。";
        }
        if (defaultProducerCount == 0 && rocketTemplateCount == 0) {
            return "已配置 name-server 与 producer.group, 但仍无 DefaultMQProducer 与 RocketMQTemplate, 请用 --debug 查看 RocketMQAutoConfiguration " +
                    "各 @Bean 的 Negative match, 或检查 spring.autoconfigure.exclude、依赖版本。";
        }
        if (defaultProducerCount > 0 && rocketTemplateCount == 0) {
            return "存在 DefaultMQProducer 但无 RocketMQTemplate, 与官方 ProducerOrConsumerPropertyCondition 预期不符, 请核对 RocketMQ 版本与自动配置。";
        }
        if (rocketTemplateCount > 0 && (msgProducerCount == 0 || txProducerCount == 0 || batchProducerCount == 0)) {
            return "已有 RocketMQTemplate, 但 instancescale 某一类 Producer 未注册, 请查 instancescaleRocketMQAutoConfiguration 中 @ConditionalOnMissingBean 是否与业务自定义 Bean 冲突。";
        }
        if (mqTemplateCount == 0 && msgProducerCount > 0 && txProducerCount > 0 && batchProducerCount > 0) {
            return "三类 instancescale Producer 均存在但无 MQTemplate, 请查是否已有自定义 MQTemplate 命中 @ConditionalOnMissingBean。";
        }
        if (mqTemplateCount > 0) {
            return "MQTemplate 已创建, 链路正常。";
        }
        return "无 RocketMQTemplate 导致 instancescale Producer / MQTemplate 整条链路未装配, 优先核对线上合并后的 rocketmq.producer.group。";
    }
}