package com.instancescale.a2a.http;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

/**
 * 基于 RestTemplate 的 A2A HTTP 客户端实现。
 * 连接/读取超时由注入的 RestTemplate 决定（应用自定义超时时自动生效）。
 *
 * <p>实现 A2aHttpClient 接口，封装 Spring RestTemplate 的 GET/POST 调用。
 * 用于 A2A Agent Card 拉取和 JSON-RPC 请求发送。</p>
 */
public class RestTemplateA2aHttpClient implements A2aHttpClient {
    private final RestTemplate restTemplate;

    public RestTemplateA2aHttpClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Override
    public <T> T get(String url, Class<T> responseType) {
        ResponseEntity<T> response = restTemplate.getForEntity(url, responseType);
        return response.getBody();
    }

    @Override
    public <T> T post(String url, Object request, Class<T> responseType) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Object> entity = new HttpEntity<>(request, headers);
        ResponseEntity<T> response = restTemplate.postForEntity(url, entity, responseType);
        return response.getBody();
    }
}