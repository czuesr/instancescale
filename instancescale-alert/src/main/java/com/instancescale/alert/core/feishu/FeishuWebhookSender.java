package com.instancescale.alert.core.feishu;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/**
 * 飞书自定义机器人 Webhook 消息发送器。
 * <p>
 * 通过飞书 Webhook URL 发送文本消息（msg_type=text），
 * 支持签名校验（HmacSHA256）。使用 Java 11+ HttpClient 发送 HTTP 请求。
 * </p>
 *
 * @author InstanceScale
 */
public class FeishuWebhookSender {

    /** HTTP 客户端，连接超时 5 秒 */
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    /**
     * 发送文本消息到飞书 Webhook。
     *
     * @param webhookUrl 飞书 Webhook URL
     * @param secret     签名密钥，为空时不签名
     * @param text       消息文本内容
     * @throws IllegalStateException 当 Webhook URL 未配置、HTTP 错误或 API 返回错误时抛出
     */
    public void sendText(String webhookUrl, String secret, String text) {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            throw new IllegalStateException("Feishu webhook URL is not configured");
        }

        JSONObject body = new JSONObject();
        long timestamp = System.currentTimeMillis() / 1000;
        if (secret != null && !secret.isBlank()) {
            body.put("timestamp", String.valueOf(timestamp));
            body.put("sign", sign(timestamp, secret));
        }
        body.put("msg_type", "text");
        JSONObject content = new JSONObject();
        content.put("text", text);
        body.put("content", content);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(webhookUrl))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toJSONString(), StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Feishu webhook HTTP " + response.statusCode() + ": " + response.body());
            }

            JSONObject result = JSON.parseObject(response.body());
            if (result != null && result.getIntValue("code", 0) != 0) {
                throw new IllegalStateException("Feishu API error: " + result.getString("msg"));
            }
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to send Feishu message", ex);
        }
    }

    /**
     * 生成飞书 Webhook 签名。
     * <p>
     * 使用 HmacSHA256 算法，对 "timestamp\nsecret" 字符串进行签名，结果 Base64 编码。
     * </p>
     *
     * @param timestamp 时间戳（秒）
     * @param secret    签名密钥
     * @return Base64 编码的签名字符串
     */
    static String sign(long timestamp, String secret) {
        try {
            String stringToSign = timestamp + "\n" + secret;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] signData = mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signData);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign Feishu request", ex);
        }
    }
}
