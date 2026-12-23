package com.instancescale.a2a.model;

/**
 * A2A 任务状态机。
 *
 * <p>状态流转规则：</p>
 * <ul>
 *   <li>SUBMITTED → WORKING → COMPLETED：正常执行成功路径；</li>
 *   <li>SUBMITTED → WORKING → FAILED：执行异常或超时路径；</li>
 *   <li>任意状态 → CANCELED：调用方主动取消任务。</li>
 * </ul>
 *
 * <p>状态定义遵循 A2A 协议规范，确保不同 Agent 之间状态语义一致。</p>
 */
public enum TaskState {
    /** 已提交，等待处理 */
    SUBMITTED,
    /** 正在执行中 */
    WORKING,
    /** 执行完成 */
    COMPLETED,
    /** 执行失败（含超时） */
    FAILED,
    /** 已取消 */
    CANCELED
}