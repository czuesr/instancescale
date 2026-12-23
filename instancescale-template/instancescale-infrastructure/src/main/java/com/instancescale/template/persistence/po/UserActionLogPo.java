package com.instancescale.template.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 用户操作日志持久化对象。
 */
@Data
@TableName("template_user_action_log")
public class UserActionLogPo {

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;
    private String logId;
    private String userNo;
    private String actionType;
    private String actionDesc;
    private String module;
    private String requestUrl;
    private String requestMethod;
    private String clientIp;
    private Boolean success;
    private Long duration;
    private String traceId;
    private OffsetDateTime createTime;
}
