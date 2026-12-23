package com.instancescale.rocketmq.template.localmessage.task;

import com.instancescale.rocketmq.enums.LocalMessageStatusEnum;
import com.instancescale.rocketmq.template.localmessage.core.CompositeLocalMessageFailedHandler;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageFailedHandler;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageRepository;
import com.instancescale.rocketmq.template.localmessage.entity.LocalMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 本地消息补偿定时任务
 * <p>
 * 定期扫描长时间卡在 PENDING 或 SENT 状态的消息，将其标记为 FAILED。
 * 防止消息永久滞留，保证系统的最终一致性。
 * </p>
 *
 * <p>补偿策略：
 * <ul>
 *   <li>PENDING 卡住：消息长时间未被中继任务处理（可能中继任务故障）</li>
 *   <li>SENT 卡住：消息已发送但长时间未被消费确认（可能消费者故障）</li>
 *   <li>PENDING/SENT → FAILED 使用状态 CAS，仅更新成功时回调 {@link LocalMessageFailedHandler}</li>
 * </ul>
 * SENDING 超时只回退 PENDING，不回调。
 * </p>
 *
 * <p>默认阈值：30 分钟无进展即视为卡住，可通过配置调整。</p>
 *
 * <p>调度频率：默认每 60 秒执行一次，可通过 instancescale.rocketmq.local-message.compensation-interval-ms 配置。</p>
 */
@Slf4j
public class LocalMessageCompensationTask {

    private final LocalMessageRepository repository;
    private final CompositeLocalMessageFailedHandler failedHandler;

    /**
     * @param repository     本地消息仓储
     * @param failedHandlers 可选 FAILED 补偿回调；没有 Bean 时不回调
     */
    public LocalMessageCompensationTask(LocalMessageRepository repository,
                                        ObjectProvider<LocalMessageFailedHandler> failedHandlers) {
        this.repository = repository;
        this.failedHandler = new CompositeLocalMessageFailedHandler(failedHandlers);
    }

    /**
     * 补偿卡住的消息
     * <p>
     * 将超过 30 分钟无进展的 PENDING 和 SENT 状态消息标记为 FAILED。
     * 防止消息永久滞留，保证系统的最终一致性。
     * </p>
     *
     * <p>补偿策略：
     * <ul>
     *   <li>PENDING 卡住：消息长时间未被中继任务处理（可能中继任务故障）</li>
     *   <li>SENT 卡住：消息已发送但长时间未被消费确认（可能消费者故障）</li>
     * </ul>
     * </p>
     *
     * <p>补偿流程：
     * <ol>
     *   <li>计算截止时间：30 分钟前</li>
     *   <li>查询 PENDING 卡住的消息（最后更新时间 < 截止时间）</li>
     *   <li>CAS：PENDING → FAILED，仅命中一行时回调失败处理器</li>
     *   <li>查询 SENT 卡住的消息（最后更新时间 < 截止时间）</li>
     *   <li>CAS：SENT → FAILED，仅命中一行时回调失败处理器</li>
     * </ol>
     * </p>
     *
     * <p>默认阈值：30 分钟无进展即视为卡住，可通过配置调整。</p>
     *
     * <p>调度频率：默认每 60 秒执行一次，可通过 instancescale.rocketmq.local-message.compensation-interval-ms 配置。</p>
     */
    @Scheduled(fixedDelayString = "${instancescale.rocketmq.local-message.compensation-interval-ms:60000}")
    public void compensateStuckMessages() {
        // 计算截止时间：30 分钟前
        OffsetDateTime deadline = OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(30);

        // 补偿 PENDING 卡住的消息（中继任务可能故障）。CAS 避免覆盖已 SENT/SENDING/COMPLETED 的行。
        List<LocalMessage> stuckPending = repository.findStuckMessages("PENDING", deadline, 50);
        for (LocalMessage msg : stuckPending) {
            String errorMessage = "补偿: PENDING超过30分钟无进展";
            boolean persisted = repository.compareAndSetStatus(
                    msg.getMessageId(), msg.getTopic(),
                    LocalMessageStatusEnum.PENDING, LocalMessageStatusEnum.FAILED, errorMessage);
            if (!persisted) {
                log.info("[LocalMessageCompensationTask] PENDING→FAILED CAS 未命中, 跳过回调: messageId={}",
                        msg.getMessageId());
                continue;
            }
            msg.setStatus(LocalMessageStatusEnum.FAILED);
            msg.setErrorMessage(errorMessage);
            log.warn("[LocalMessageCompensationTask] PENDING超时标记失败: messageId={}, businessKey={}", msg.getMessageId(), msg.getBusinessKey());
            failedHandler.onFailed(msg);
        }

        // 补偿 SENT 卡住的消息（消费者可能故障）
        List<LocalMessage> stuckSent = repository.findStuckMessages("SENT", deadline, 50);
        for (LocalMessage msg : stuckSent) {
            String errorMessage = "补偿: SENT超过30分钟无确认";
            boolean persisted = repository.compareAndSetStatus(
                    msg.getMessageId(), msg.getTopic(),
                    LocalMessageStatusEnum.SENT, LocalMessageStatusEnum.FAILED, errorMessage);
            if (!persisted) {
                log.info("[LocalMessageCompensationTask] SENT→FAILED CAS 未命中, 跳过回调: messageId={}",
                        msg.getMessageId());
                continue;
            }
            msg.setStatus(LocalMessageStatusEnum.FAILED);
            msg.setErrorMessage(errorMessage);
            log.warn("[LocalMessageCompensationTask] SENT超时标记失败: messageId={}, businessKey={}", msg.getMessageId(), msg.getBusinessKey());
            failedHandler.onFailed(msg);
        }

        // SENDING 短超时回退 PENDING，避免 claim 后进程崩溃永久卡住。仅当仍是 SENDING 时回退。
        OffsetDateTime sendingDeadline = OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(5);
        List<LocalMessage> stuckSending = repository.findStuckMessages("SENDING", sendingDeadline, 50);
        for (LocalMessage msg : stuckSending) {
            String errorMessage = "补偿: SENDING超过5分钟回退PENDING";
            boolean persisted = repository.compareAndSetStatus(
                    msg.getMessageId(), msg.getTopic(),
                    LocalMessageStatusEnum.SENDING, LocalMessageStatusEnum.PENDING, errorMessage);
            if (!persisted) {
                log.info("[LocalMessageCompensationTask] SENDING→PENDING CAS 未命中: messageId={}",
                        msg.getMessageId());
                continue;
            }
            msg.setStatus(LocalMessageStatusEnum.PENDING);
            msg.setErrorMessage(errorMessage);
            msg.setNextRetryTime(OffsetDateTime.now(ZoneOffset.UTC));
            log.warn("[LocalMessageCompensationTask] SENDING超时回退PENDING: messageId={}, businessKey={}",
                    msg.getMessageId(), msg.getBusinessKey());
        }
    }
}
