package com.instancescale.template.dto.res.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 登录成功响应：访问令牌 + 当前用户资料。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "登录响应")
public class UserLoginResDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "访问令牌，后续请求放在 Authorization: Bearer")
    private String token;

    @Schema(description = "令牌有效期（秒）")
    private Long expireSeconds;

    @Schema(description = "当前用户")
    private UserApiResDTO user;
}
