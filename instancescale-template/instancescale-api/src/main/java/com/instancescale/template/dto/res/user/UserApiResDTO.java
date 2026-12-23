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
 * 用户 API 响应 DTO。
 * <p>
 * 对外暴露的用户信息，不包含敏感字段（如密码）。
 * </p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "用户信息")
public class UserApiResDTO implements Serializable {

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

    @Schema(description = "头像文件ID")
    private String avatarFid;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "简介")
    private String bio;

    @Schema(description = "状态: 1-正常 2-冻结 3-注销")
    private Byte status;

    @Schema(description = "注册渠道: 1-设备端 2-PC端 3-云端")
    private Byte registerChannel;

    @Schema(description = "用户类型: 1-普通用户 2-管理员")
    private Byte userType;

    @Schema(description = "默认语言")
    private String defaultLanguage;

    @Schema(description = "是否开启邮件通知")
    private Boolean emailNoticeEnabled;

    @Schema(description = "是否开启站内信通知")
    private Boolean notificationEnabled;

    @Schema(description = "创建时间")
    private OffsetDateTime createTime;

    @Schema(description = "修改时间")
    private OffsetDateTime modifyTime;
}
