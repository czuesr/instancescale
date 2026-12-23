# instancescale-job

任务调度。默认 `instancescale.job.mode=local`，用 `@AutoJob` 跑本地 Cron；存在 Redisson 时跨实例互斥。`mode=xxl` 可切换到 XXL-JOB。

坐标：`io.instancescale:instancescale-job:1.0-SNAPSHOT`。

```java
@AutoJob(cron = "0 */5 * * * ?", desc = "商品心跳指标")
public void productHeartbeat() { ... }
```
