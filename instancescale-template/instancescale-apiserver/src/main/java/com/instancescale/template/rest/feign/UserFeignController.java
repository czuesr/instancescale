package com.instancescale.template.rest.feign;

import com.instancescale.common.annotation.RequireUserLogin;
import com.instancescale.common.context.UserContext;
import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.ratelimit.annotation.RateLimit;
import com.instancescale.template.api.feign.UserFeignApi;
import com.instancescale.template.converter.UserResConverter;
import com.instancescale.template.dto.res.user.UserFeignResDTO;
import com.instancescale.template.persistence.po.UserPo;
import com.instancescale.template.service.domain.UserDomainService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户 Feign 服务端 Controller。
 * <p>
 * 只返回当前登录用户，避免内部接口把全站用户资料暴露出去。
 * </p>
 */
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/feign/user")
@RequiredArgsConstructor
public class UserFeignController implements UserFeignApi {

    private final UserDomainService userDomainService;
    private final UserResConverter userResConverter;

    @Override
    @RequireUserLogin
    @RateLimit(key = "'feign-user:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 60, windowSeconds = 60, message = "查询过于频繁，请稍后再试")
    @GetMapping("/get")
    public ApiResult<UserFeignResDTO> get() {
        UserContext context = UserContext.get();
        if (context == null || !StringUtils.hasText(context.getUserNo())) {
            throw new InstanceScaleException(BaseErrorCode.USER_NOT_LOGIN);
        }
        UserPo userPo = userDomainService.getByUserNo(context.getUserNo());
        if (userPo == null) {
            throw new InstanceScaleException(BaseErrorCode.RESOURCE_NOT_FOUND, "用户不存在");
        }
        return ApiResult.success(userResConverter.po2FeignDto(userPo));
    }
}
