package com.instancescale.rocketmq.template.localmessage.exception;

/**
 * 本地消息表异常
 * <p>
 * 本地消息表模式中抛出的运行时异常，用于标识消息保存、序列化、业务操作失败等场景。
 * 异常会导致事务回滚，确保消息和业务操作的一致性。
 * </p>
 *
 * <p>使用场景：
 * <ul>
 *   <li>消息体序列化失败（LocalMessageTemplate.buildMessage）</li>
 *   <li>业务操作失败（LocalMessageTemplate.sendInTransaction）</li>
 *   <li>消息保存失败（LocalMessageRepository.save）</li>
 * </ul>
 * </p>
 *
 * <p>异常处理：
 * <ul>
 *   <li>在 @Transactional 方法中抛出时，事务会自动回滚</li>
 *   <li>异常信息包含失败原因，便于问题排查</li>
 * </ul>
 * </p>
 */
public class LocalMessageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LocalMessageException() {
        super();
    }

    public LocalMessageException(String message) {
        super(message);
    }

    public LocalMessageException(String message, Throwable cause) {
        super(message, cause);
    }

    public LocalMessageException(Throwable cause) {
        super(cause);
    }

    public LocalMessageException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }
}
