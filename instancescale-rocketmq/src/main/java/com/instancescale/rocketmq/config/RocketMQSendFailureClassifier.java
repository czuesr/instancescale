package com.instancescale.rocketmq.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.remoting.exception.RemotingException;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.nio.channels.ClosedChannelException;

/**
 * RocketMQ 发送失败分类器
 * <p>
 * 用于判断消息发送异常是否为可恢复的网络故障（瞬态异常）。
 * 可恢复异常触发自动重试，不可恢复异常直接抛出。
 * </p>
 *
 * <p>可恢复异常类型：
 * <ul>
 *   <li>RemotingException - RocketMQ 网络通信异常</li>
 *   <li>IOException - IO 异常（含子类：ConnectException、SocketTimeoutException、ClosedChannelException）</li>
 *   <li>消息关键词匹配：connect、connection reset、connection refused、broken pipe、timeout、channel、closed</li>
 * </ul>
 * </p>
 *
 * <p>重试策略中使用此类判断是否需要重试：
 * <pre>
 * if (isTransientNetwork(e)) {
 *     // 等待退避时间后重试
 * } else {
 *     // 直接抛出，不重试
 * }
 * </pre>
 * </p>
 */
@Slf4j
public final class RocketMQSendFailureClassifier {
    private RocketMQSendFailureClassifier() {
    }

    /**
     * 判断异常是否为可恢复的瞬态网络故障
     * <p>
     * 遍历异常链（cause chain），通过异常类型和消息内容双重判断。
     * 只要异常链中任一层级匹配即返回 true。
     * </p>
     *
     * <p>判断策略：
     * <ol>
     *   <li>异常类型判断：RemotingException、IOException、ConnectException、SocketTimeoutException、ClosedChannelException</li>
     *   <li>消息关键词兜底：connect、connection reset、connection refused、broken pipe、timeout、channel、closed</li>
     *   <li>异常链遍历：从当前异常到根异常逐层检查，任一层级匹配即返回 true</li>
     * </ol>
     * </p>
     *
     * <p>使用场景：
     * <pre>
     * if (isTransientNetwork(e)) {
     *     // 等待退避时间后重试（如 200ms -> 400ms -> 800ms）
     * } else {
     *     // 直接抛出，不重试（如消息格式错误、权限不足等）
     * }
     * </pre>
     * </p>
     *
     * @param e 待判断的异常
     * @return true 表示可恢复（应重试），false 表示不可恢复（直接抛出）
     */
    public static boolean isTransientNetwork(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            // 异常类型判断
            if (t instanceof RemotingException) {
                return true;
            }
            if (t instanceof IOException) {
                return true;
            }
            if (t instanceof ConnectException || t instanceof SocketTimeoutException || t instanceof ClosedChannelException) {
                return true;
            }
            // 消息关键词兜底判断（处理非标准异常消息）
            String m = t.getMessage();
            if (m != null) {
                String lower = m.toLowerCase();
                if (lower.contains("connect") || lower.contains("connection reset") || lower.contains("connection refused") || lower.contains("broken pipe") || lower.contains("timeout") || lower.contains("channel") || lower.contains("closed")) {
                    return true;
                }
            }
        }
        return false;
    }
}
