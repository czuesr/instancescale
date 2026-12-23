package com.instancescale.template.dto.res.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 当前用户操作日志响应。
 */
@Data
@Schema(description = "用户操作日志")
public class UserActionLogResDTO {

    @Schema(description = "日志ID")
    private String logId;

    @Schema(description = "操作类型")
    private String actionType;

    @Schema(description = "操作描述")
    private String actionDesc;

    @Schema(description = "业务模块")
    private String module;

    @Schema(description = "请求路径")
    private String requestUrl;

    @Schema(description = "HTTP 方法")
    private String requestMethod;

    @Schema(description = "客户端 IP")
    private String clientIp;

    @Schema(description = "链路 ID")
    private String traceId;

    @Schema(description = "是否成功")
    private Boolean success;

    @Schema(description = "耗时毫秒")
    private Long duration;

    @Schema(description = "创建时间")
    private OffsetDateTime createTime;
}
