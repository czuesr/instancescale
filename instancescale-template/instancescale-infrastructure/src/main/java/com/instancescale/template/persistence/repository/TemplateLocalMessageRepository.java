package com.instancescale.template.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.instancescale.rocketmq.enums.LocalMessageStatusEnum;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageRepository;
import com.instancescale.rocketmq.template.localmessage.entity.LocalMessage;
import com.instancescale.template.persistence.mapper.LocalMessagePoMapper;
import com.instancescale.template.persistence.po.LocalMessagePo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * 模板本地消息仓储。
 * <p>用条件更新实现 {@code claimForSend} 与状态 CAS，保证多实例不会双投。</p>
 */
@Repository
@RequiredArgsConstructor
public class TemplateLocalMessageRepository implements LocalMessageRepository {

    private final LocalMessagePoMapper mapper;

    @Override
    public boolean save(LocalMessage message) {
        return mapper.insert(toPo(message)) > 0;
    }

    @Override
    public boolean updateByMessageId(LocalMessage message) {
        LambdaUpdateWrapper<LocalMessagePo> wrapper = new LambdaUpdateWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getMessageId, message.getMessageId())
                .set(LocalMessagePo::getBusinessKey, message.getBusinessKey())
                .set(LocalMessagePo::getMessageBody, message.getMessageBody())
                .set(LocalMessagePo::getBodyClassName, message.getBodyClassName())
                .set(LocalMessagePo::getTopic, message.getTopic())
                .set(LocalMessagePo::getTag, message.getTag())
                .set(LocalMessagePo::getStatus, message.getStatus())
                .set(LocalMessagePo::getRetryCount, message.getRetryCount())
                .set(LocalMessagePo::getMaxRetries, message.getMaxRetries())
                .set(LocalMessagePo::getErrorMessage, message.getErrorMessage())
                .set(LocalMessagePo::getLastSendTime, message.getLastSendTime())
                .set(LocalMessagePo::getNextRetryTime, message.getNextRetryTime())
                .set(LocalMessagePo::getModifyTime, OffsetDateTime.now(ZoneOffset.UTC));
        return mapper.update(null, wrapper) > 0;
    }

    @Override
    public Optional<LocalMessage> findById(Long id) {
        return Optional.ofNullable(mapper.selectById(id)).map(this::toEntity);
    }

    @Override
    public Optional<LocalMessage> findByBusinessKey(String businessKey, String topic) {
        LocalMessagePo po = mapper.selectOne(new LambdaQueryWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getBusinessKey, businessKey)
                .eq(LocalMessagePo::getTopic, topic)
                .last("LIMIT 1"));
        return Optional.ofNullable(po).map(this::toEntity);
    }

    @Override
    public List<LocalMessage> findPendingMessages(int limit, OffsetDateTime now) {
        List<LocalMessagePo> rows = mapper.selectList(new LambdaQueryWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getStatus, LocalMessageStatusEnum.PENDING)
                .and(w -> w.isNull(LocalMessagePo::getNextRetryTime)
                        .or()
                        .le(LocalMessagePo::getNextRetryTime, now))
                .orderByAsc(LocalMessagePo::getCreateTime)
                .last("LIMIT " + Math.max(limit, 1)));
        return rows.stream().map(this::toEntity).toList();
    }

    @Override
    public long countFailed() {
        return mapper.selectCount(new LambdaQueryWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getStatus, LocalMessageStatusEnum.FAILED));
    }

    @Override
    public boolean claimForSend(String messageId, String topic) {
        LambdaUpdateWrapper<LocalMessagePo> wrapper = new LambdaUpdateWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getMessageId, messageId)
                .eq(LocalMessagePo::getTopic, topic)
                .eq(LocalMessagePo::getStatus, LocalMessageStatusEnum.PENDING)
                .set(LocalMessagePo::getStatus, LocalMessageStatusEnum.SENDING)
                .set(LocalMessagePo::getModifyTime, OffsetDateTime.now(ZoneOffset.UTC));
        return mapper.update(null, wrapper) == 1;
    }

    @Override
    public boolean compareAndSetStatus(String messageId, String topic,
                                       LocalMessageStatusEnum from, LocalMessageStatusEnum to, String errorMessage) {
        LambdaUpdateWrapper<LocalMessagePo> wrapper = new LambdaUpdateWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getMessageId, messageId)
                .eq(LocalMessagePo::getTopic, topic)
                .eq(LocalMessagePo::getStatus, from)
                .set(LocalMessagePo::getStatus, to)
                .set(LocalMessagePo::getModifyTime, OffsetDateTime.now(ZoneOffset.UTC));
        if (errorMessage != null) {
            wrapper.set(LocalMessagePo::getErrorMessage, errorMessage);
        }
        return mapper.update(null, wrapper) == 1;
    }

    @Override
    public boolean rescheduleSending(LocalMessage message) {
        LambdaUpdateWrapper<LocalMessagePo> wrapper = new LambdaUpdateWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getMessageId, message.getMessageId())
                .eq(LocalMessagePo::getTopic, message.getTopic())
                .eq(LocalMessagePo::getStatus, LocalMessageStatusEnum.SENDING)
                .set(LocalMessagePo::getStatus, LocalMessageStatusEnum.PENDING)
                .set(LocalMessagePo::getRetryCount, message.getRetryCount())
                .set(LocalMessagePo::getErrorMessage, message.getErrorMessage())
                .set(LocalMessagePo::getLastSendTime, message.getLastSendTime())
                .set(LocalMessagePo::getNextRetryTime, message.getNextRetryTime())
                .set(LocalMessagePo::getModifyTime, OffsetDateTime.now(ZoneOffset.UTC));
        return mapper.update(null, wrapper) == 1;
    }

    @Override
    public List<LocalMessage> findStuckMessages(String status, OffsetDateTime deadline, int limit) {
        LocalMessageStatusEnum statusEnum = LocalMessageStatusEnum.valueOf(status);
        List<LocalMessagePo> rows = mapper.selectList(new LambdaQueryWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getStatus, statusEnum)
                .lt(LocalMessagePo::getModifyTime, deadline)
                .orderByAsc(LocalMessagePo::getModifyTime)
                .last("LIMIT " + Math.max(limit, 1)));
        return rows.stream().map(this::toEntity).toList();
    }

    @Override
    public void complete(String messageId, String topic) {
        // 消费可能早于 Relay 把 SENDING 标成 SENT，短暂重试避免误判失败。
        for (int attempt = 0; attempt < 8; attempt++) {
            if (compareAndSetStatus(messageId, topic, LocalMessageStatusEnum.SENT, LocalMessageStatusEnum.COMPLETED, null)
                    || compareAndSetStatus(messageId, topic, LocalMessageStatusEnum.SENDING, LocalMessageStatusEnum.COMPLETED, null)
                    || compareAndSetStatus(messageId, topic, LocalMessageStatusEnum.PENDING, LocalMessageStatusEnum.COMPLETED, null)) {
                return;
            }
            LocalMessagePo current = findRow(messageId, topic);
            if (current != null && current.getStatus() == LocalMessageStatusEnum.COMPLETED) {
                return;
            }
            try {
                Thread.sleep(15L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        LocalMessagePo current = findRow(messageId, topic);
        throw new IllegalStateException("local message complete missed: messageId=" + messageId
                + ", topic=" + topic
                + ", status=" + (current == null ? "MISSING" : current.getStatus()));
    }

    private LocalMessagePo findRow(String messageId, String topic) {
        return mapper.selectOne(new LambdaQueryWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getMessageId, messageId)
                .eq(LocalMessagePo::getTopic, topic)
                .last("LIMIT 1"));
    }

    @Override
    public void touchLastSendTime(String messageId, String topic, OffsetDateTime lastSendTime) {
        mapper.update(null, new LambdaUpdateWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getMessageId, messageId)
                .eq(LocalMessagePo::getTopic, topic)
                .set(LocalMessagePo::getLastSendTime, lastSendTime)
                .set(LocalMessagePo::getModifyTime, OffsetDateTime.now(ZoneOffset.UTC)));
    }

    @Override
    public void fail(String messageId, String topic, String reason) {
        mapper.update(null, new LambdaUpdateWrapper<LocalMessagePo>()
                .eq(LocalMessagePo::getMessageId, messageId)
                .eq(LocalMessagePo::getTopic, topic)
                .set(LocalMessagePo::getStatus, LocalMessageStatusEnum.FAILED)
                .set(LocalMessagePo::getErrorMessage, reason)
                .set(LocalMessagePo::getModifyTime, OffsetDateTime.now(ZoneOffset.UTC)));
    }

    private LocalMessagePo toPo(LocalMessage message) {
        LocalMessagePo po = new LocalMessagePo();
        po.setMessageId(message.getMessageId());
        po.setBusinessKey(message.getBusinessKey());
        po.setMessageBody(message.getMessageBody());
        po.setBodyClassName(message.getBodyClassName());
        po.setTopic(message.getTopic());
        po.setTag(message.getTag());
        po.setStatus(message.getStatus());
        po.setRetryCount(message.getRetryCount());
        po.setMaxRetries(message.getMaxRetries());
        po.setErrorMessage(message.getErrorMessage());
        po.setLastSendTime(message.getLastSendTime());
        po.setNextRetryTime(message.getNextRetryTime());
        return po;
    }

    private LocalMessage toEntity(LocalMessagePo po) {
        return LocalMessage.builder()
                .messageId(po.getMessageId())
                .businessKey(po.getBusinessKey())
                .messageBody(po.getMessageBody())
                .bodyClassName(po.getBodyClassName())
                .topic(po.getTopic())
                .tag(po.getTag())
                .status(po.getStatus())
                .retryCount(po.getRetryCount())
                .maxRetries(po.getMaxRetries())
                .errorMessage(po.getErrorMessage())
                .lastSendTime(po.getLastSendTime())
                .nextRetryTime(po.getNextRetryTime())
                .build();
    }
}
