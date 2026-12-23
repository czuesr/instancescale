package com.instancescale.template.api.feign;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.template.dto.res.user.UserFeignResDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 用户 Feign 调用接口。
 * <p>
 * 供其他微服务通过 Feign 调用本服务的当前用户查询能力。
 * </p>
 */
@Tag(name = "用户 Feign")
public interface UserFeignApi {

    @Operation(summary = "查询当前用户", description = "Feign调用-查询当前登录用户")
    ApiResult<UserFeignResDTO> get();
}
