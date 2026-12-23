package com.instancescale.template.dto.req.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 用户更新请求 DTO。
 * <p>
 * 用于修改用户信息，所有字段均可选（非必填的字段不更新）。
 * </p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "用户更新请求")
public class UserApiReqDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "用户ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "用户ID不能为空")
    @Min(value = 1, message = "用户ID不合法")
    private Long id;

    @Schema(description = "手机号")
    @Pattern(regexp = "^$|^1\\d{10}$", message = "手机号格式不正确")
    private String phone;

    @Schema(description = "邮箱")
    @Email(message = "邮箱格式不正确")
    @Size(max = 254, message = "邮箱不能超过254个字符")
    private String email;

    @Schema(description = "头像文件ID")
    @Size(max = 512, message = "头像文件ID过长")
    private String avatarFid;

    @Schema(description = "昵称")
    @Size(max = 32, message = "昵称不能超过32个字符")
    private String nickname;

    @Schema(description = "简介")
    @Size(max = 500, message = "简介不能超过500个字符")
    private String bio;

    @Schema(description = "默认语言")
    @Size(max = 32, message = "默认语言过长")
    private String defaultLanguage;

    @Schema(description = "是否开启邮件通知")
    private Boolean emailNoticeEnabled;

    @Schema(description = "是否开启站内信通知")
    private Boolean notificationEnabled;
}
