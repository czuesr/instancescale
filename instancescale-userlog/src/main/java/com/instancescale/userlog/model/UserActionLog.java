package com.instancescale.userlog.model;

import com.instancescale.userlog.enums.UserActionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 用户操作日志数据模型
 * ============================================================
 * 本类是用户操作日志的核心数据载体，记录一次用户操作的完整信息。
 * 由 UserLogAspect 构建，通过 UserLogSender 发送到 MQ 或日志系统。
 *
 * 字段分类：
 * ┌─ 基础信息 ──────────────────────────────────────────┐
 * │  logId         - 唯一日志ID（UUID，去横线）            │
 * │  actionType    - 操作类型枚举（LOGIN/LOGOUT 等）       │
 * │  actionCategory- 操作分类（与 UserActionType.category 对应）│
 * │  actionDesc    - 操作描述（支持 SpEL 动态生成）        │
 * │  actionTime    - 操作发生时间                          │
 * │  duration      - 方法执行耗时（毫秒）                   │
 * └──────────────────────────────────────────────────────┘
 * ┌─ 用户信息 ──────────────────────────────────────────┐
 * │  userNo / userId / nickname / phone                   │
 * │  从 UserContext 线程上下文获取，标识操作者身份          │
 * └──────────────────────────────────────────────────────┘
 * ┌─ 服务信息 ──────────────────────────────────────────┐
 * │  sourceService - 来源微服务名称                        │
 * │  module        - 业务模块名称                          │
 * │  businessType  - 业务子类型                            │
 * │  businessId    - 关联业务实体 ID                       │
 * │  businessName  - 关联业务实体名称                      │
 * └──────────────────────────────────────────────────────┘
 * ┌─ 请求上下文 ────────────────────────────────────────┐
 * │  requestUrl / requestMethod / clientIp / userAgent    │
 * │  os / browser / deviceId / appVersion / channel       │
 * └──────────────────────────────────────────────────────┘
 * ┌─ 执行结果 ──────────────────────────────────────────┐
 * │  success / resultCode / resultMessage                 │
 * │  requestParams / responseSummary                      │
 * │  extra（Map 扩展字段）                                │
 * └──────────────────────────────────────────────────────┘
 * ┌─ 链路追踪 ──────────────────────────────────────────┐
 * │  traceId - SkyWalking 分布式链路追踪 ID               │
 * └──────────────────────────────────────────────────────┘
 * ┌─ 地理信息 ──────────────────────────────────────────┐
 * │  country / province / city / longitude / latitude     │
 * │  预留字段，可通过 IP 定位服务填充                       │
 * └──────────────────────────────────────────────────────┘
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserActionLog implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 唯一日志标识（UUID，去掉横线） */
    private String logId;

    /** 用户编号（从 UserContext 获取） */
    private String userNo;

    /** 用户数字ID（预留） */
    private Long userId;

    /** 用户昵称 */
    private String nickname;

    /** 用户手机号 */
    private String phone;

    /** 操作类型枚举，如 LOGIN、LOGOUT 等 */
    private UserActionType actionType;

    /** 操作分类，与 actionType.getCategory() 一致，用于 MQ tag 路由 */
    private String actionCategory;

    /** 操作描述文本，支持通过 SpEL 动态生成 */
    private String actionDesc;

    /** 来源微服务名称（即哪个服务产生了这条日志） */
    private String sourceService;

    /** 业务模块名称（如 order、pay、user 等） */
    private String module;

    /** 业务子类型（如 pay_success、order_cancel 等） */
    private String businessType;

    /** 关联的业务实体 ID（支持 SpEL 动态取值） */
    private String businessId;

    /** 关联的业务实体名称（支持 SpEL 动态取值） */
    private String businessName;

    /** 操作发生时间 */
    private LocalDateTime actionTime;

    /** HTTP 请求 URL */
    private String requestUrl;

    /** HTTP 请求方法（GET/POST/PUT/DELETE 等） */
    private String requestMethod;

    /** 客户端真实 IP 地址（多级代理穿透） */
    private String clientIp;

    /** 浏览器 User-Agent 原始字符串 */
    private String userAgent;

    /** 设备类型（Mobile/Tablet/PC） */
    private String deviceType;

    /** 操作系统（Windows/macOS/iOS/Android/Linux 等） */
    private String os;

    /** 浏览器名称（Chrome/Firefox/Safari/Edge 等） */
    private String browser;

    /** 设备唯一标识（从请求头 X-Device-Id 获取） */
    private String deviceId;

    /** 客户端应用版本（从请求头 X-App-Version 获取） */
    private String appVersion;

    /** 渠道标识（从请求头 X-Channel 获取） */
    private String channel;

    /** 方法执行耗时（毫秒） */
    private Long duration;

    /** 操作是否成功 */
    private Boolean success;

    /** HTTP 状态码（200/500 等） */
    private Integer resultCode;

    /** 错误信息（方法抛出异常时的 message） */
    private String resultMessage;

    /** 请求参数 JSON 序列化结果（可能被截断） */
    private String requestParams;

    /** 响应结果摘要（JSON，截断至 500 字符） */
    private String responseSummary;

    /** 扩展数据（Map 类型，通过 SpEL 表达式动态获取） */
    private Map<String, Object> extra;

    /** SkyWalking 分布式链路追踪 ID */
    private String traceId;

    /** 国家（预留字段，可通过 IP 定位填充） */
    private String country;

    /** 省份（预留字段） */
    private String province;

    /** 城市（预留字段） */
    private String city;

    /** 经度（预留字段） */
    private Double longitude;

    /** 纬度（预留字段） */
    private Double latitude;
}
