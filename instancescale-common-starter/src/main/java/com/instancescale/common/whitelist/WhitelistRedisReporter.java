package com.instancescale.common.whitelist;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.util.CollectionUtils;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 白名单 Redis 上报器。
 * <p>
 * 监听 {@link ApplicationReadyEvent} 事件，在 Spring 应用完全就绪后自动触发上报逻辑。
 * 将本服务的公开 API 路径（包括用户接口和管理员接口）上报到 Redis Hash 中，
 * 供网关或统一认证中心进行白名单校验使用。
 * </p>
 *
 * <h3>上报流程</h3>
 * <ol>
 *   <li>通过 {@link PublicApiPathScanner} 扫描当前应用的所有公开 API 路径</li>
 *   <li>将扫描结果与配置中的静态兜底路径合并</li>
 *   <li>使用 {@link WhitelistPathListJsonCodec} 将路径集合序列化为 JSON</li>
 *   <li>以 Redis Hash 结构存储，Key 为白名单类型（用户/管理员），Field 为应用名，Value 为路径 JSON</li>
 * </ol>
 *
 * <h3>Redis 数据结构</h3>
 * <pre>
 * Hash Key: {keyPrefix}:user  -> {appName: "[\"/api/v1/public/user/info\",...]"}
 * Hash Key: {keyPrefix}:admin -> {appName: "[\"/api/v1/admin/config\",...]"}
 * </pre>
 *
 * @author InstanceScale
 * @see PublicApiPathScanner
 * @see WhitelistReportProperties
 */
@Slf4j
@RequiredArgsConstructor
public class WhitelistRedisReporter implements ApplicationListener<ApplicationReadyEvent> {

    /** Redis 字符串模板，用于执行 Redis 操作 */
    private final StringRedisTemplate redisTemplate;

    /** API 路径扫描器，负责发现当前应用的公开接口 */
    private final PublicApiPathScanner scanner;

    /** 白名单上报配置属性 */
    private final WhitelistReportProperties reportProperties;

    /**
     * 应用就绪事件回调，执行白名单上报的核心逻辑。
     * <p>
     * 从 Spring 环境中获取应用名称，扫描公开 API 路径，
     * 合并静态兜底路径后分别上报用户接口和管理员接口的白名单到 Redis。
     * </p>
     *
     * @param event Spring 应用就绪事件
     */
    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        // 获取当前应用名称，用作 Redis Hash 的 field
        String appName = event.getApplicationContext().getEnvironment()
                .getProperty("spring.application.name", "unknown");
        String keyPrefix = reportProperties.getKeyPrefix();

        // 扫描公开 API 路径
        PublicApiPathScanner.ScanResult result = scanner.scan();
        // 合并扫描结果与配置的静态兜底路径（去重）
        Set<String> userPaths = merge(result.getUserPaths(), reportProperties.getUserStaticFallback());
        Set<String> adminPaths = merge(result.getAdminPaths(), reportProperties.getAdminStaticFallback());

        // 构造 Redis Hash Key
        String userHashKey = WhitelistRedisKeys.userWhitelistHashKey(keyPrefix);
        String adminHashKey = WhitelistRedisKeys.adminWhitelistHashKey(keyPrefix);

        // 执行上报
        int userCount = reportToRedis(userHashKey, appName, userPaths);
        int adminCount = reportToRedis(adminHashKey, appName, adminPaths);

        log.info("[whitelist][report] completed appName={} userHashKey={} userPaths={} adminHashKey={} adminPaths={}",
                appName, userHashKey, userCount, adminHashKey, adminCount);
    }

    /**
     * 合并扫描到的路径集合与静态兜底路径。
     * <p>
     * 使用 {@link LinkedHashSet} 保持插入顺序并自动去重。
     * </p>
     *
     * @param scanned        通过注解扫描发现的路径集合
     * @param staticFallback 配置文件中手动指定的静态兜底路径列表
     * @return 合并去重后的路径集合
     */
    private Set<String> merge(Set<String> scanned, List<String> staticFallback) {
        Set<String> merged = new LinkedHashSet<>(scanned);
        if (!CollectionUtils.isEmpty(staticFallback)) {
            merged.addAll(staticFallback);
        }
        return merged;
    }

    /**
     * 将路径集合上报到 Redis Hash 中。
     *
     * @param hashKey Redis Hash 的 Key
     * @param appName 应用名称，作为 Hash 的 field
     * @param paths   要上报的路径集合
     * @return 实际上报的路径数量；如果路径集合为空则跳过上报并返回 0
     */
    private int reportToRedis(String hashKey, String appName, Set<String> paths) {
        if (CollectionUtils.isEmpty(paths)) {
            log.info("[whitelist][report] skip empty hashKey={} appName={}", hashKey, appName);
            return 0;
        }
        // 将路径集合序列化为 JSON 字符串
        String value = WhitelistPathListJsonCodec.serializePaths(paths);
        // 存入 Redis Hash：hashKey -> {appName: pathsJson}
        redisTemplate.opsForHash().put(hashKey, appName, value);
        return paths.size();
    }
}
