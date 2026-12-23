package com.instancescale.a2a.model;

import org.springframework.ai.chat.messages.Message;

import java.util.List;
import java.util.Map;

/**
 * A2A 任务实体。
 *
 * <p>A2A 协议的核心数据结构，贯穿整个任务生命周期。采用 Java Record 不可变设计，每次状态变更创建新实例。</p>
 *
 * <p>任务状态机流转：</p>
 * <ul>
 *   <li>SUBMITTED → WORKING：SkillHandler 开始执行时；</li>
 *   <li>WORKING → COMPLETED：SkillHandler 执行成功；</li>
 *   <li>WORKING → FAILED：SkillHandler 执行异常或超时；</li>
 *   <li>任意状态 → CANCELED：调用方发送 tasks/cancel 请求。</li>
 * </ul>
 *
 * <p>多轮对话支持：history 字段保存完整的消息历史（UserMessage/AssistantMessage/ToolResponseMessage），
 * taskId 在多轮对话中贯穿复用，sessionId 标识一次完整会话。</p>
 *
 * @param id              任务唯一ID，多轮对话中贯穿使用（taskId 语义）
 * @param sessionId       会话ID，标识一次多轮对话
 * @param state           任务状态：SUBMITTED/WORKING/COMPLETED/FAILED/CANCELED
 * @param statusMessage   完成/失败时的状态消息（Message 类型，便于携带富文本）
 * @param statusTimestamp 状态变更时间戳
 * @param history         上下文消息历史
 * @param artifacts       任务产物（如报告 HTML）
 * @param metadata        扩展元数据（如 templateId、previewUrl、timeout 等）
 */
public record Task(String id, Long sessionId, TaskState state, Message statusMessage, String statusTimestamp, List<Message> history,
                   List<Artifact> artifacts, Map<String, Object> metadata) {}