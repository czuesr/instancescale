package com.instancescale.alert.core.feishu;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.instancescale.alert.core.config.AlertCoreConfig;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 飞书开放平台消息发送器。
 * <p>
 * 通过飞书开放平台 API 发送消息，支持 open_id / user_id / email 等接收者类型，
 * 可发送到个人用户。需要配置 appId/appSecret 并获取 tenant_access_token。
 * </p>
 * <p>
 * 参考：<a href="https://open.feishu.cn/document/server-docs/im-v1/message/create">创建消息</a>
 * </p>
 *
 * @author InstanceScale
 */
public class FeishuAppMessageSender {

    /** 飞书消息 API URL 前缀 */
    private final String messagesUrlPrefix;
    /** Token 提供者 */
    private final FeishuAppTokenProvider tokenProvider;
    /** HTTP 客户端 */
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    /**
     * 构造函数。
     *
     * @param app          飞书应用配置
     * @param tokenProvider Token 提供者
     */
    public FeishuAppMessageSender(AlertCoreConfig.FeishuAppConfig app, FeishuAppTokenProvider tokenProvider) {
        String base = app.getBaseUrl() == null || app.getBaseUrl().isBlank()
                ? "https://open.feishu.cn"
                : app.getBaseUrl().trim().replaceAll("/$", "");
        this.messagesUrlPrefix = base + "/open-apis/im/v1/messages";
        this.tokenProvider = tokenProvider;
    }

    /**
     * 发送文本消息到指定接收者。
     *
     * @param receiveId     接收者 ID（open_id/user_id/email 等）
     * @param receiveIdType 接收者 ID 类型，默认 "open_id"
     * @param text          消息文本内容
     * @throws IllegalStateException 当接收者未配置、HTTP 错误或 API 返回错误时抛出
     */
    public void sendText(String receiveId, String receiveIdType, String text) {
        if (receiveId == null || receiveId.isBlank()) {
            throw new IllegalStateException("Feishu receive-id is not configured");
        }

        String type = (receiveIdType == null || receiveIdType.isBlank()) ? "open_id" : receiveIdType.trim();
        String token = tokenProvider.getTenantAccessToken();

        JSONObject content = new JSONObject();
        content.put("text", text);
        JSONObject body = new JSONObject();
        body.put("receive_id", receiveId.trim());
        body.put("msg_type", "text");
        body.put("content", content.toJSONString());

        String query = "receive_id_type=" + URLEncoder.encode(type, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(messagesUrlPrefix + "?" + query))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(body.toJSONString(), StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Feishu message HTTP " + response.statusCode() + ": " + response.body());
            }
            JSONObject result = JSON.parseObject(response.body());
            if (result != null && result.getIntValue("code") != 0) {
                throw new IllegalStateException(
                        "Feishu message error: " + result.getString("msg") + " (code=" + result.getIntValue("code") + ")");
            }
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to send Feishu app message", ex);
        }
    }
}
