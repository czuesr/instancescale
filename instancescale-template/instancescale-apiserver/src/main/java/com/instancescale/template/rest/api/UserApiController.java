package com.instancescale.template.rest.api;

import com.instancescale.common.annotation.RequireUserLogin;
import com.instancescale.ratelimit.annotation.RateLimit;
import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.api.response.VoidResDto;
import com.instancescale.parametervalid.annotation.ParameterValidation;
import com.instancescale.template.api.api.UserApi;
import com.instancescale.common.context.UserContext;
import com.instancescale.template.auth.LoginTokenService;
import com.instancescale.template.dto.req.user.UserApiLoginDTO;
import com.instancescale.template.dto.req.user.UserApiPasswordDTO;
import com.instancescale.template.dto.req.user.UserApiRegisterDTO;
import com.instancescale.template.dto.req.user.UserApiReqDTO;
import com.instancescale.template.dto.res.user.UserApiResDTO;
import com.instancescale.template.dto.res.user.UserFeignResDTO;
import com.instancescale.template.dto.res.user.UserLoginResDTO;
import com.instancescale.template.feign.UserFeignClient;
import com.instancescale.template.service.api.api.UserApiService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 用户 HTTP 接口。
 * <p>只接收请求并包装响应，注册、查询、修改、删除交给 {@link UserApiService}。</p>
 */
@Tag(name = "用户管理", description = "用户注册、查询、修改、删除")
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserApiController implements UserApi {

    private final UserApiService userApiService;
    private final LoginTokenService loginTokenService;
    private final UserFeignClient userFeignClient;

    @Operation(summary = "用户注册", description = "注册新用户并返回访问令牌，同一手机号不可重复注册")
    @Override
    @PostMapping("/register")
    @ParameterValidation
    @RateLimit(key = "'register:' + #p0.phone + ':' + T(com.instancescale.common.web.ClientIps).current()", limit = 5, windowSeconds = 60, message = "注册过于频繁，请稍后再试")
    public ApiResult<UserLoginResDTO> register(@RequestBody UserApiRegisterDTO req) {
        UserApiResDTO user = userApiService.register(req);
        return ApiResult.success(issueLogin(user));
    }

    @Operation(summary = "用户登录", description = "校验手机号和密码，返回访问令牌")
    @Override
    @PostMapping("/login")
    @ParameterValidation
    @RateLimit(key = "'login:' + #p0.phone + ':' + T(com.instancescale.common.web.ClientIps).current()", limit = 10, windowSeconds = 60, message = "登录过于频繁，请稍后再试")
    public ApiResult<UserLoginResDTO> login(@RequestBody UserApiLoginDTO req) {
        return ApiResult.success(issueLogin(userApiService.login(req)));
    }

    @Operation(summary = "退出登录")
    @Override
    @RequireUserLogin
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/logout")
    @RateLimit(key = "'user-logout:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 20, windowSeconds = 60, message = "退出过于频繁，请稍后再试")
    public ApiResult<VoidResDto> logout() {
        UserContext context = UserContext.get();
        if (context != null) {
            loginTokenService.revoke(context.getTokenId());
        }
        return ApiResult.success(VoidResDto.VOID);
    }

    @Operation(summary = "退出全部会话")
    @Override
    @RequireUserLogin
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/logout-all")
    @RateLimit(key = "'user-logout-all:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 10, windowSeconds = 60, message = "退出过于频繁，请稍后再试")
    public ApiResult<VoidResDto> logoutAll() {
        UserContext context = UserContext.get();
        if (context != null) {
            loginTokenService.revokeAll(context.getUserNo());
        }
        return ApiResult.success(VoidResDto.VOID);
    }

    @Operation(summary = "当前登录用户")
    @Override
    @RequireUserLogin
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/me")
    @RateLimit(key = "'user-me:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 60, windowSeconds = 60, message = "查询过于频繁，请稍后再试")
    public ApiResult<UserApiResDTO> me() {
        return ApiResult.success(userApiService.me());
    }

    @Operation(summary = "根据ID查询用户")
    @Override
    @RequireUserLogin
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/get")
    @RateLimit(key = "'user-get:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 60, windowSeconds = 60, message = "查询过于频繁，请稍后再试")
    public ApiResult<UserApiResDTO> get(@RequestParam Long id) {
        return ApiResult.success(userApiService.get(id));
    }

    @Operation(summary = "修改用户")
    @Override
    @RequireUserLogin
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/update")
    @RateLimit(key = "'user-update:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 20, windowSeconds = 60, message = "修改过于频繁，请稍后再试")
    @ParameterValidation
    public ApiResult<VoidResDto> update(@RequestBody UserApiReqDTO req) {
        userApiService.update(req);
        return ApiResult.success(VoidResDto.VOID);
    }

    @Operation(summary = "修改密码")
    @Override
    @RequireUserLogin
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/password")
    @RateLimit(key = "'user-password:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 5, windowSeconds = 60, message = "改密过于频繁，请稍后再试")
    @ParameterValidation
    public ApiResult<VoidResDto> changePassword(@RequestBody UserApiPasswordDTO req) {
        userApiService.changePassword(req);
        UserContext context = UserContext.get();
        if (context != null) {
            loginTokenService.revokeAll(context.getUserNo());
        }
        return ApiResult.success(VoidResDto.VOID);
    }

    @Operation(summary = "删除用户")
    @Override
    @RequireUserLogin
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/delete")
    @RateLimit(key = "'user-delete:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 5, windowSeconds = 60, message = "删除过于频繁，请稍后再试")
    public ApiResult<VoidResDto> delete(@RequestParam Long id) {
        userApiService.delete(id);
        UserContext context = UserContext.get();
        if (context != null) {
            loginTokenService.revokeAll(context.getUserNo());
        }
        return ApiResult.success(VoidResDto.VOID);
    }

    @Operation(summary = "查询当前用户")
    @Override
    @RequireUserLogin
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/list")
    @RateLimit(key = "'user-list:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 60, windowSeconds = 60, message = "查询过于频繁，请稍后再试")
    public ApiResult<List<UserApiResDTO>> list() {
        return ApiResult.success(userApiService.list());
    }

    @Operation(summary = "当前用户操作日志")
    @Override
    @RequireUserLogin
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/logs")
    @RateLimit(key = "'user-logs:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 60, windowSeconds = 60, message = "查询过于频繁，请稍后再试")
    public ApiResult<List<com.instancescale.template.dto.res.user.UserActionLogResDTO>> logs() {
        return ApiResult.success(userApiService.logs());
    }

    @Operation(summary = "Feign 查询当前用户")
    @Override
    @RequireUserLogin
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/peer")
    @RateLimit(key = "'user-peer:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 30, windowSeconds = 60, message = "查询过于频繁，请稍后再试")
    public ApiResult<UserFeignResDTO> peer() {
        return userFeignClient.get();
    }

    private UserLoginResDTO issueLogin(UserApiResDTO user) {
        String token = loginTokenService.issue(user.getUserNo());
        return UserLoginResDTO.builder()
                .token(token)
                .expireSeconds(loginTokenService.expireSeconds())
                .user(user)
                .build();
    }
}
