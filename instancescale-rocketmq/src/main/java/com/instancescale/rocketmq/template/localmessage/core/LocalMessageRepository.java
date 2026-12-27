package com.instancescale.rocketmq.template.localmessage.core;

import com.instancescale.rocketmq.enums.LocalMessageStatusEnum;
import com.instancescale.rocketmq.template.localmessage.entity.LocalMessage;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 本地消息仓储接口
 * <p>
 * 业务方需实现此接口，对接自己的数据库表。
 * 本地消息表模式的核心存储层，负责消息的 CRUD 操作。
 * </p>
 *
 * <p>实现要求：
 * <ul>
 *   <li>save 和 updateByMessageId 需在业务事务内调用，保证原子性</li>
 *   <li>findPendingMessages 查询条件：status=PENDING AND nextRetryTime <= now</li>
 *   <li>findStuckMessages 查询条件：status=指定状态 AND 最后更新时间 < deadline</li>
 *   <li>complete 和 fail 方法用于更新消息状态</li>
 *   <li>compareAndSetStatus 必须带 status=from 条件，避免覆盖已变化的状态</li>
 *   <li>rescheduleSending 必须带 status=SENDING 条件，把失败重试写回 PENDING</li>
 * </ul>
 * </p>
 *
 * <p>数据库表设计建议：
 * <pre>
 * CREATE TABLE local_message (
 *     id BIGINT PRIMARY KEY AUTO_INCREMENT,
 *     message_id VARCHAR(64) UNIQUE NOT NULL,
 *     business_key VARCHAR(128),
 *     message_body TEXT,
 *     body_class_name VARCHAR(256),
 *     topic VARCHAR(128),
 *     tag VARCHAR(128),
 *     status TINYINT DEFAULT 0,
 *     retry_count INT DEFAULT 0,
 *     max_retries INT DEFAULT 3,
 *     last_send_time TIMESTAMP,
 *     next_retry_time TIMESTAMP,
 *     error_message TEXT,
 *     created_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 *     updated_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 *     INDEX idx_status_next_retry (status, next_retry_time),
 *     INDEX idx_business_key (business_key, topic)
 * );
 * </pre>
 * </p>
 */
public interface LocalMessageRepository {

    /**
     * 保存消息（在业务事务内调用）
     *
     * @param message 本地消息实体
     * @return 保存是否成功
     */
    boolean save(LocalMessage message);

    /**
     * 更新消息（在业务事务内或定时任务中调用）
     *
     * @param message 本地消息实体（需设置 messageId）
     * @return 更新是否成功
     */
    boolean updateByMessageId(LocalMessage message);

    /**
     * 根据 ID 查询消息
     *
     * @param id 主键 ID
     * @return 消息 Optional
     */
    Optional<LocalMessage> findById(Long id);

    /**
     * 根据业务键和 Topic 查询消息
     * <p>用于幂等检查，防止同一业务键重复保存消息。</p>
     *
     * @param businessKey 业务键
     * @param topic       Topic
     * @return 消息 Optional
     */
    Optional<LocalMessage> findByBusinessKey(String businessKey, String topic);

    /**
     * 查询待发送消息
     * <p>条件：status=PENDING AND nextRetryTime <= now</p>
     *
     * @param limit 最大返回条数
     * @param now   当前时间
     * @return 待发送消息列表
     */
    List<LocalMessage> findPendingMessages(int limit, OffsetDateTime now);

    /**
     * 原子 claim：PENDING → SENDING，成功返回 true。
     * <p>
     * 实现方必须：{@code UPDATE local_message SET status=SENDING WHERE message_id=? AND topic=? AND status=PENDING}
     *（或 {@code SELECT ... FOR UPDATE SKIP LOCKED} 批 claim）。
     * </p>
     * <p>
     * <strong>默认返回 false</strong>：未覆盖时禁止发送，避免多实例双投。
     * 单实例演示请在业务仓储中实现真实 claim，或显式覆盖为条件更新。
     * </p>
     */
    default boolean claimForSend(String messageId, String topic) {
        return false;
    }

    /** 失败消息数量，供健康检查使用。未实现时返回 0。 */
    default long countFailed() {
        return 0L;
    }

    /**
     * CAS status: UPDATE ... SET status=to, error_message=? WHERE message_id AND topic AND status=from.
     * <p>
     * 仅当当前状态仍为 {@code from} 时更新为 {@code to}。
     * 默认返回 false：未覆盖时补偿与重试耗尽不会把行标成 FAILED，避免误回调。
     * </p>
     *
     * @param messageId    业务消息 ID
     * @param topic        Topic
     * @param from         期望的当前状态
     * @param to           目标状态
     * @param errorMessage 错误信息；为 null 时不修改 error_message
     * @return true if exactly one row updated
     */
    default boolean compareAndSetStatus(String messageId, String topic,
            LocalMessageStatusEnum from, LocalMessageStatusEnum to, String errorMessage) {
        return false;
    }

    /**
     * 发送失败后的重试写回：仅当当前仍是 SENDING 时改回 PENDING，并写入重试次数、错误和下次时间。
     * <p>
     * 默认返回 false。未覆盖时中继不会用无条件 {@code updateByMessageId} 覆盖已经 SENT / COMPLETED 的行。
     * </p>
     *
     * @param message 已填好 retryCount、errorMessage、lastSendTime、nextRetryTime 的消息
     * @return true if exactly one SENDING row was updated
     */
    default boolean rescheduleSending(LocalMessage message) {
        return false;
    }

    /**
     * 查询卡住的消息
     * <p>条件：status=指定状态 AND 最后更新时间 < deadline</p>
     *
     * @param status   消息状态（PENDING 或 SENT）
     * @param deadline 截止时间
     * @param limit    最大返回条数
     * @return 卡住的消息列表
     */
    List<LocalMessage> findStuckMessages(String status, OffsetDateTime deadline, int limit);

    /**
     * 标记消息为已完成
     *
     * @param messageId 业务消息 ID
     * @param topic     Topic
     */
    void complete(String messageId, String topic);

    /**
     * 记录最后一次成功发送时间。默认空实现，模板仓储应覆盖。
     */
    default void touchLastSendTime(String messageId, String topic, OffsetDateTime lastSendTime) {
    }

    /**
     * 标记消息为失败
     *
     * @param messageId 业务消息 ID
     * @param topic     Topic
     * @param reason    失败原因
     */
    void fail(String messageId, String topic, String reason);
}
