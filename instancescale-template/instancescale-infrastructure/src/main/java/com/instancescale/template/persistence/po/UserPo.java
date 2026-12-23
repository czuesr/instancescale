package com.instancescale.template.persistence.po;

import com.baomidou.mybatisplus.annotation.*;
import com.instancescale.model.po.impl.BasePo;
import com.instancescale.template.enums.ChannelEnum;
import com.instancescale.template.enums.UserStatusEnum;
import com.instancescale.template.enums.UserTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.OffsetDateTime;

/**
 * 用户表持久化对象。
 * <p>映射 {@code template_user} 列与枚举字段，不包含注册或状态流转行为。</p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("template_user")
public class UserPo extends BasePo {

    private String userNo;
    private String phone;
    private String phoneHash;
    private String email;
    private String emailHash;
    private String password;
    private String avatarFid;
    private String nickname;
    private String bio;
    private UserStatusEnum status;
    private ChannelEnum registerChannel;
    private UserTypeEnum userType;
    private String defaultLanguage;
    private Boolean emailNoticeEnabled;
    private Boolean notificationEnabled;
}
