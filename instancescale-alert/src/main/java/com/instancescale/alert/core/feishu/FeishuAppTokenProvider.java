package com.instancescale.alert.core.feishu;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.instancescale.alert.core.config.AlertCoreConfig;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

/**
 * 飞书开放平台 Tenant Access Token 提供者。
 * <p>
 * 通过 app_id 和 app_secret 获取 tenant_access_token，
 * 内置缓存和提前 60 秒刷新机制，避免频繁请求飞书 API。
 * 使用双重检查锁保证并发安全。
 * </p>
 *
 * @author InstanceScale
 */
public class FeishuAppTokenProvider {

    /** Token 获取 URL */
    private final String tokenUrl;
    /** 飞书应用 App ID */
    private final String appId;
    /** 飞书应用 App Secret */
    private final String appSecret;
    /** HTTP 客户端 */
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    /** 缓存的 Token */
    private volatile String cachedToken;
    /** Token 过期时间 */
    private volatile Instant expireAt = Instant.EPOCH;

    /**
     * 构造函数。
     *
     * @param app 飞书应用配置
     */
    public FeishuAppTokenProvider(AlertCoreConfig.FeishuAppConfig app) {
        String base = normalizeBaseUrl(app.getBaseUrl());
        this.tokenUrl = base + "/open-apis/auth/v3/tenant_access_token/internal";
        this.appId = app.getAppId();
        this.appSecret = app.getAppSecret();
    }

    /**
     * 获取 Tenant Access Token（带缓存）。
     * <p>
     * 在过期前 60 秒自动刷新，使用双重检查锁保证线程安全。
     * </p>
     *
     * @return Tenant Access Token
     * @throws IllegalStateException 当配置缺失或请求失败时抛出
     */
    public String getTenantAccessToken() {
        if (cachedToken != null && Instant.now().isBefore(expireAt.minusSeconds(60))) {
            return cachedToken;
        }

        synchronized (this) {
            if (cachedToken != null && Instant.now().isBefore(expireAt.minusSeconds(60))) {
                return cachedToken;
            }

            refreshToken();
            return cachedToken;
        }
    }

    private void refreshToken() {
        if (appId == null || appId.isBlank() || appSecret == null || appSecret.isBlank()) {
            throw new IllegalStateException("Feishu app-id / app-secret is not configured");
        }

        JSONObject body = new JSONObject();
        body.put("app_id", appId);
        body.put("app_secret", appSecret);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(tokenUrl))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toJSONString(), StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Feishu token HTTP " + response.statusCode() + ": " + response.body());
            }

            JSONObject result = JSON.parseObject(response.body());
            if (result == null || result.getIntValue("code", -1) != 0) {
                throw new IllegalStateException("Feishu token API error: "
                        + (result != null ? result.getString("msg") : response.body()));
            }

            cachedToken = result.getString("tenant_access_token");
            int expire = result.getIntValue("expire", 7200);
            expireAt = Instant.now().plusSeconds(expire);
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to obtain Feishu tenant_access_token", ex);
        }
    }

    private static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "https://open.feishu.cn";
        }
        String trimmed = baseUrl.trim();
        if (trimmed.endsWith("/")) {
            return trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
