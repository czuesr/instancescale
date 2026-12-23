package com.instancescale.rocketmq.core.message;

import com.instancescale.common.context.AdminContext;
import com.instancescale.common.context.UserContext;

/**
 * MQ 消息线程上下文填充器
 * <p>
 * 在消息发送前，自动将当前线程的 UserContext 和 AdminContext 快照到 MQMessage 中。
 * 消费者收到消息后可从 MQMessage 中恢复上下文，实现跨服务的用户/管理员上下文传播。
 * </p>
 *
 * <p>设计要点：
 * <ul>
 *   <li>仅在消息的上下文字段为 null 时填充（避免覆盖业务方手动设置的值）</li>
 *   <li>使用快照模式（snapshot），通过 Builder 深拷贝关键字段，避免线程上下文变更影响已发送的消息</li>
 *   <li>快照采用独立的 Builder 构建，确保消息持有独立的上下文副本，不受源上下文生命周期影响</li>
 *   <li>即使 UserContext.get() 返回的对象后续被修改，已快照的消息不受影响</li>
 * </ul>
 * </p>
 *
 * <p>传播链路：
 * <pre>
 * 服务A(线程上下文 ThreadLocal) -> fillIfAbsent() 快照 -> MQMessage(userContext/adminContext)
 *     -> RocketMQ Broker(序列化传输) -> 消费者反序列化 -> 从 MQMessage 中恢复上下文
 * </pre>
 * </p>
 *
 * <p>使用场景：
 * <ul>
 *   <li>用户下单 -> 消息携带 userId -> 通知服务可获取用户信息发送通知</li>
 *   <li>管理员操作 -> 消息携带 employeeNumber -> 审计服务可追踪操作人</li>
 * </ul>
 * </p>
 *
 * <p>注意事项：
 * <ul>
 *   <li>此工具类使用 final 修饰，不允许实例化（静态工具类模式）</li>
 *   <li>snapshot 方法为 private，仅在 fillIfAbsent 内部调用</li>
 *   <li>如果消息已手动设置了上下文（非 null），不会被覆盖</li>
 * </ul>
 * </p>
 */
public final class MQMessageThreadContextFiller {
    /** 私有构造方法，防止实例化（静态工具类模式） */
    private MQMessageThreadContextFiller() {
    }

    /**
     * 如果消息的上下文字段为空，则从当前线程上下文快照填充
     * <p>该方法在消息发送前调用，确保每条消息都携带发送时的线程上下文快照。</p>
     *
     * <p>填充策略：
     * <ul>
     *   <li>仅当 message.getUserContext() == null 时才填充（不覆盖业务方手动设置的值）</li>
     *   <li>仅当 message.getAdminContext() == null 时才填充</li>
     *   <li>如果 ThreadLocal 中没有上下文（返回 null），则不填充</li>
     * </ul>
     * </p>
     *
     * @param message 待填充的 MQ 消息（可为 null，null 时直接返回）
     */
    public static void fillIfAbsent(MQMessage<?> message) {
        if (message == null) {
            return;
        }
        // 填充用户上下文（仅当消息中未设置时）
        // UserContext 通常包含 userId、tokenId、phone 等用户身份信息
        if (message.getUserContext() == null) {
            UserContext current = UserContext.get();
            if (current != null) {
                message.setUserContext(snapshotUser(current));
            }
        }
        // 填充管理员上下文（仅当消息中未设置时）
        // AdminContext 通常包含 employeeNumber、employeeName 等管理员身份信息
        if (message.getAdminContext() == null) {
            AdminContext current = AdminContext.get();
            if (current != null) {
                message.setAdminContext(snapshotAdmin(current));
            }
        }
    }

    /**
     * 创建用户上下文快照（深拷贝关键字段）
     * <p>使用 Builder 模式逐字段拷贝，确保快照与源对象完全独立。</p>
     *
     * <p>快照的字段包括：
     * <ul>
     *   <li>userNo - 用户编号</li>
     *   <li>nickname - 用户昵称</li>
     *   <li>phone - 手机号</li>
     *   <li>email - 邮箱</li>
     *   <li>languageCode - 语言代码（用于国际化）</li>
     *   <li>tokenId - 令牌 ID（用于身份验证）</li>
     * </ul>
     * </p>
     *
     * @param src 源 UserContext 对象
     * @return 独立的 UserContext 副本
     */
    private static UserContext snapshotUser(UserContext src) {
        return UserContext.builder()
                .userNo(src.getUserNo())
                .nickname(src.getNickname())
                .phone(src.getPhone())
                .email(src.getEmail())
                .languageCode(src.getLanguageCode())
                .tokenId(src.getTokenId())
                .build();
    }

    /**
     * 创建管理员上下文快照（深拷贝关键字段）
     * <p>使用 Builder 模式逐字段拷贝，确保快照与源对象完全独立。</p>
     *
     * <p>快照的字段包括：
     * <ul>
     *   <li>employeeNumber - 员工编号</li>
     *   <li>employeeName - 员工姓名</li>
     *   <li>languageCode - 语言代码（用于国际化）</li>
     * </ul>
     * </p>
     *
     * @param src 源 AdminContext 对象
     * @return 独立的 AdminContext 副本
     */
    private static AdminContext snapshotAdmin(AdminContext src) {
        return AdminContext.builder()
                .employeeNumber(src.getEmployeeNumber())
                .employeeName(src.getEmployeeName())
                .languageCode(src.getLanguageCode())
                .build();
    }
}
