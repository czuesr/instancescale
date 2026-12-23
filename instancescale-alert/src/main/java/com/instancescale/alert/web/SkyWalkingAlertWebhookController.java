package com.instancescale.alert.web;

import com.instancescale.alert.core.adapter.SkyWalkingAlertAdapter;
import com.instancescale.alert.core.model.AlertEvent;
import com.instancescale.alert.core.routing.AlertDispatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * SkyWalking OAP Webhook 告警接收控制器。
 * <p>
 * 接收 SkyWalking OAP 平台发出的 Webhook 告警 JSON，
 * 通过 {@link SkyWalkingAlertAdapter} 转换为统一的 {@link AlertEvent}，
 * 再由 {@link AlertDispatcher} 路由到飞书或邮件通知。
 * </p>
 * <p>
 * 默认路径：{@code /instancescale/alert/skywalking}，可通过配置自定义。
 * </p>
 *
 * @author InstanceScale
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@ConditionalOnWebApplication
@ConditionalOnProperty(prefix = "instancescale.alert.gateway", name = "enabled", havingValue = "true")
public class SkyWalkingAlertWebhookController {

    /** SkyWalking 告警适配器 */
    private final SkyWalkingAlertAdapter adapter;
    /** 告警分发器 */
    private final AlertDispatcher dispatcher;

    /**
     * 接收 SkyWalking Webhook 告警并分发通知。
     *
     * @param body SkyWalking OAP 发送的原始 JSON 请求体
     * @return 分发结果，包含接收数、发送数和跳过数
     */
    @PostMapping("${instancescale.alert.gateway.skywalking-path:/instancescale/alert/skywalking}")
    public ResponseEntity<Map<String, Object>> receive(@RequestBody String body) {
        List<AlertEvent> events = adapter.adapt(body);
        AlertDispatcher.DispatchResult result = dispatcher.dispatch(events);
        log.info("SkyWalking alert webhook: received={}, sent={}, skipped={}",
                result.received(), result.sent(), result.skipped());
        return ResponseEntity.ok(Map.of(
                "received", result.received(),
                "sent", result.sent(),
                "skipped", result.skipped()
        ));
    }
}
