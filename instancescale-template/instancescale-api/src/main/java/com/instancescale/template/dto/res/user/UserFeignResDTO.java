package com.instancescale.template.dto.res.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.time.OffsetDateTime;

/**
 * 用户 Feign 调用响应 DTO。
 * <p>
 * 供其他微服务调用时使用的精简版用户信息。
 * </p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "用户信息(Feign)")
public class UserFeignResDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "用户ID")
    private Long id;

    @Schema(description = "用户编号(全局唯一)")
    private String userNo;

    @Schema(description = "手机号")
    private String phone;

    @Schema(description = "邮箱")
    private String email;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "状态: 1-正常 2-冻结 3-注销")
    private Byte status;

    @Schema(description = "用户类型: 1-普通用户 2-管理员")
    private Byte userType;

    @Schema(description = "创建时间")
    private OffsetDateTime createTime;
}
