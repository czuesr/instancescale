package com.instancescale.template.job;

import com.instancescale.job.annotation.AutoJob;
import com.instancescale.monitor.facade.MonitoringFacade;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 示例定时任务：演示 {@code @AutoJob} 与业务指标上报。
 * 多实例部署且存在 Redisson 时，同一时刻只有一个副本执行。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProductHeartbeatJob {

    private final MonitoringFacade monitoringFacade;

    @AutoJob(cron = "0 */5 * * * ?", jobHandler = "productHeartbeat", jobDesc = "商品心跳指标")
    public void heartbeat() {
        monitoringFacade.increment("product.heartbeat");
        log.debug("product heartbeat recorded");
    }
}
