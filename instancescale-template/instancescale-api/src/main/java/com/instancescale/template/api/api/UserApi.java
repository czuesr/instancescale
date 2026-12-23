package com.instancescale.template.api.api;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.api.response.VoidResDto;
import com.instancescale.template.dto.req.user.UserApiLoginDTO;
import com.instancescale.template.dto.req.user.UserApiPasswordDTO;
import com.instancescale.template.dto.req.user.UserApiRegisterDTO;
import com.instancescale.template.dto.req.user.UserApiReqDTO;
import com.instancescale.template.dto.res.user.UserApiResDTO;
import com.instancescale.template.dto.res.user.UserLoginResDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 用户管理 API 接口。
 * <p>
 * 定义对外暴露的 REST 接口，Controller 层实现此接口。
 * </p>
 */
@Tag(name = "用户管理")
public interface UserApi {

    @Operation(summary = "用户注册", description = "注册新用户并返回访问令牌，同一手机号不可重复注册")
    ApiResult<UserLoginResDTO> register(
            @Parameter(description = "注册请求参数") @RequestBody UserApiRegisterDTO req);

    @Operation(summary = "用户登录", description = "校验手机号和密码，返回访问令牌")
    ApiResult<UserLoginResDTO> login(
            @Parameter(description = "登录请求参数") @RequestBody UserApiLoginDTO req);

    @Operation(summary = "退出登录", description = "吊销当前访问令牌")
    ApiResult<VoidResDto> logout();

    @Operation(summary = "退出全部会话", description = "吊销当前用户全部访问令牌")
    ApiResult<VoidResDto> logoutAll();

    @Operation(summary = "当前登录用户", description = "返回当前登录用户资料")
    ApiResult<UserApiResDTO> me();

    @Operation(summary = "根据ID查询用户", description = "只能查询当前登录用户")
    ApiResult<UserApiResDTO> get(
            @Parameter(description = "用户ID") @RequestParam Long id);

    @Operation(summary = "修改用户", description = "只能修改当前登录用户")
    ApiResult<VoidResDto> update(
            @Parameter(description = "用户信息") @RequestBody UserApiReqDTO req);

    @Operation(summary = "修改密码", description = "校验原密码后更新，并吊销该用户全部登录令牌")
    ApiResult<VoidResDto> changePassword(
            @Parameter(description = "改密请求") @RequestBody UserApiPasswordDTO req);

    @Operation(summary = "删除用户", description = "只能删除当前登录用户")
    ApiResult<VoidResDto> delete(
            @Parameter(description = "用户ID") @RequestParam Long id);

    @Operation(summary = "查询当前用户", description = "返回当前登录用户，而不是全站用户列表")
    ApiResult<List<UserApiResDTO>> list();

    @Operation(summary = "当前用户操作日志", description = "返回当前登录用户最近 50 条操作日志")
    ApiResult<List<com.instancescale.template.dto.res.user.UserActionLogResDTO>> logs();

    @Operation(summary = "Feign 查询当前用户", description = "演示本服务通过 Feign 调用 /feign/user/get")
    ApiResult<com.instancescale.template.dto.res.user.UserFeignResDTO> peer();
}
