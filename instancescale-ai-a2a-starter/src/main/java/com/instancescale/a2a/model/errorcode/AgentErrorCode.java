package com.instancescale.a2a.model.errorcode;

import com.instancescale.model.errorcode.ErrorCode;
import lombok.RequiredArgsConstructor;

/**
 * A2A 协议相关错误码。
 *
 * <p>统一的错误码定义，供 A2A 通信中的异常处理使用。
 * 实现 ErrorCode 接口，与框架的统一异常体系集成。</p>
 *
 * <p>错误码说明：</p>
 * <ul>
 *   <li>AGENT_CARD_NOT_EXIST：请求下游 Agent 的 Agent Card 失败（网络异常或地址错误）；</li>
 *   <li>AGENT_RESPONSE_IS_NULL：下游 Agent 返回空响应（服务不可用）；</li>
 *   <li>A2AERROR：A2A 协议层产生的通用错误（如 JSON-RPC 错误）。</li>
 * </ul>
 */
@RequiredArgsConstructor
public enum AgentErrorCode implements ErrorCode {
    AGENT_CARD_NOT_EXIST("AGENT_CARD_NOT_EXIST", "Agent Card 不存在或请求失败"),
    AGENT_RESPONSE_IS_NULL("AGENT_RESPONSE_IS_NULL", "请求 Agent 返回空响应"),
    A2AERROR("A2AERROR", "a2a协议产生错误"),
    ;

    private final String errorCode;
    private final String errorMsg;

    @Override
    public String getErrorCode() {
        return this.errorCode;
    }

    @Override
    public String getErrorMsg() {
        return this.errorMsg;
    }
}