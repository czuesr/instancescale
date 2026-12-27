package com.instancescale.rocketmq.template.localmessage.task;

import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.producer.MessageProducer;
import com.instancescale.rocketmq.enums.LocalMessageStatusEnum;
import com.instancescale.rocketmq.template.localmessage.core.CompositeLocalMessageFailedHandler;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageFailedHandler;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageRepository;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageSerializer;
import com.instancescale.rocketmq.template.localmessage.entity.LocalMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 本地消息中继定时任务
 * <p>
 * 定期扫描本地消息表中状态为 PENDING 的消息，将其中继到 RocketMQ。
 * 实现本地消息表模式的核心：异步可靠消息投递。
 * </p>
 *
 * <p>执行流程：
 * <ol>
 *   <li>查询待发送消息（PENDING + nextRetryTime <= now）</li>
 *   <li>反序列化消息体</li>
 *   <li>调用 MessageProducer 发送消息</li>
 *   <li>发送成功：更新状态为 SENT</li>
 *   <li>发送失败：递增重试次数，计算下次重试时间（指数退避）</li>
     *   <li>重试次数耗尽：CAS SENDING→FAILED，仅命中时回调 {@link LocalMessageFailedHandler}</li>
 * </ol>
 * </p>
 *
 * <p>指数退避策略：
 * <pre>
 * nextRetryTime = now + 2^retryCount * 5 秒
 * retryCount=1 -> 10s, retryCount=2 -> 20s, retryCount=3 -> 40s ...
 * </pre>
 * </p>
 *
 * <p>调度频率：默认每 5 秒执行一次，可通过 instancescale.rocketmq.local-message.relay-interval-ms 配置。</p>
 */
@Slf4j
public class LocalMessageRelayTask {

    private final LocalMessageRepository repository;
    private final MessageProducer messageProducer;
    private final LocalMessageSerializer serializer;
    private final CompositeLocalMessageFailedHandler failedHandler;

    /**
     * @param repository      本地消息仓储
     * @param messageProducer 消息生产者
     * @param serializer      消息体序列化器
     * @param failedHandlers  可选 FAILED 补偿回调；没有 Bean 时不回调
     */
    public LocalMessageRelayTask(LocalMessageRepository repository,
                                 MessageProducer messageProducer,
                                 LocalMessageSerializer serializer,
                                 ObjectProvider<LocalMessageFailedHandler> failedHandlers) {
        this.repository = repository;
        this.messageProducer = messageProducer;
        this.serializer = serializer;
        this.failedHandler = new CompositeLocalMessageFailedHandler(failedHandlers);
    }

    /**
     * 中继待发送消息到 MQ
     * <p>
     * 定时扫描本地消息表中状态为 PENDING 的消息，将其中继到 RocketMQ。
     * 每次最多处理 100 条消息，避免单次任务耗时过长。
     * </p>
     *
     * <p>执行流程：
     * <ol>
     *   <li>查询待发送消息（PENDING + nextRetryTime <= now）</li>
     *   <li>逐条反序列化消息体（根据 bodyClassName 还原原始类型）</li>
     *   <li>调用 MessageProducer.send() 发送消息到 MQ</li>
     *   <li>发送成功：更新状态为 SENT，记录最后发送时间</li>
     *   <li>发送失败：递增重试次数，计算下次重试时间（指数退避）</li>
     *   <li>重试次数耗尽：CAS SENDING→FAILED，仅命中时回调 LocalMessageFailedHandler</li>
     * </ol>
     * </p>
     *
     * <p>指数退避策略：
     * <pre>
     * nextRetryTime = now + 2^retryCount * 5 秒
     * retryCount=1 -> 10s, retryCount=2 -> 20s, retryCount=3 -> 40s ...
     * </pre>
     * </p>
     *
     * <p>调度频率：默认每 5 秒执行一次，可通过 instancescale.rocketmq.local-message.relay-interval-ms 配置。</p>
     */
    @Scheduled(fixedDelayString = "${instancescale.rocketmq.local-message.relay-interval-ms:5000}")
    public void relayPendingMessages() {
        List<LocalMessage> pendingList = repository.findPendingMessages(100, OffsetDateTime.now(ZoneOffset.UTC));
        if (pendingList.isEmpty()) {
            return;
        }
        log.debug("[LocalMessageRelayTask] 发现 {} 条待发送消息", pendingList.size());

        for (LocalMessage msg : pendingList) {
            // 多实例互斥：PENDING → SENDING；默认 claimForSend=false，未实现则跳过，禁止双投
            if (!repository.claimForSend(msg.getMessageId(), msg.getTopic())) {
                log.debug("[LocalMessageRelayTask] claim 失败跳过: messageId={}", msg.getMessageId());
                continue;
            }
            msg.setStatus(LocalMessageStatusEnum.SENDING);
            try {
                Object body = deserializeBody(msg);
                MQMessage<?> mqMessage = MQMessage.of(body, msg.getBusinessKey());
                messageProducer.send(msg.getTopic(), msg.getTag(), mqMessage);

                // 只允许 SENDING→SENT；消费者若已 complete 成 COMPLETED，不能被回写成 SENT
                boolean markedSent = repository.compareAndSetStatus(
                        msg.getMessageId(), msg.getTopic(),
                        LocalMessageStatusEnum.SENDING, LocalMessageStatusEnum.SENT, null);
                if (markedSent) {
                    repository.touchLastSendTime(msg.getMessageId(), msg.getTopic(), OffsetDateTime.now(ZoneOffset.UTC));
                    log.debug("[LocalMessageRelayTask] 消息发送成功: messageId={}, businessKey={}",
                            msg.getMessageId(), msg.getBusinessKey());
                } else {
                    log.debug("[LocalMessageRelayTask] 发送成功但状态已变化(可能已 COMPLETED): messageId={}",
                            msg.getMessageId());
                }
            } catch (Exception e) {
                int retryCount = msg.getRetryCount() + 1;
                msg.setRetryCount(retryCount);
                msg.setLastSendTime(OffsetDateTime.now(ZoneOffset.UTC));
                msg.setErrorMessage(e.getMessage());

                if (retryCount >= msg.getMaxRetries()) {
                    // claim 已把状态写成 SENDING；只允许从 SENDING CAS 到 FAILED，避免覆盖 SENT/COMPLETED
                    msg.setStatus(LocalMessageStatusEnum.FAILED);
                    log.error("[LocalMessageRelayTask] 消息已达最大重试次数, 标记失败: id={}", msg.getMessageId(), e);
                    boolean persisted = repository.compareAndSetStatus(
                            msg.getMessageId(), msg.getTopic(),
                            LocalMessageStatusEnum.SENDING, LocalMessageStatusEnum.FAILED, e.getMessage());
                    if (persisted) {
                        failedHandler.onFailed(msg);
                    } else {
                        log.warn("[LocalMessageRelayTask] SENDING→FAILED CAS 未命中, 跳过失败回调: messageId={}",
                                msg.getMessageId());
                    }
                } else {
                    // 回退 PENDING，允许其他实例/下次扫描再 claim
                    msg.setStatus(LocalMessageStatusEnum.PENDING);
                    msg.setNextRetryTime(OffsetDateTime.now(ZoneOffset.UTC).plusSeconds((long) Math.pow(2, retryCount) * 5));
                    log.warn("[LocalMessageRelayTask] 消息发送失败, 第{}次重试: id={}", retryCount, msg.getMessageId(), e);
                    boolean rescheduled = repository.rescheduleSending(msg);
                    if (!rescheduled) {
                        log.warn("[LocalMessageRelayTask] SENDING→PENDING CAS 未命中, 跳过重试写回: messageId={}",
                                msg.getMessageId());
                    }
                }
            }
        }
    }

    /**
     * 反序列化消息体
     * <p>根据存储的类名动态加载类型，使用序列化器还原消息体对象。</p>
     *
     * @param msg 本地消息实体
     * @return 反序列化后的消息体对象
     * @throws Exception 反序列化异常
     */
    private Object deserializeBody(LocalMessage msg) throws Exception {
        Class<?> clazz = Class.forName(msg.getBodyClassName());
        return serializer.deserialize(msg.getMessageBody(), clazz);
    }
}
