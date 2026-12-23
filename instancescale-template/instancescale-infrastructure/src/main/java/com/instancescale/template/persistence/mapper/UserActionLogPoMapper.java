package com.instancescale.template.persistence.mapper;

import com.instancescale.model.mybatis.mapper.InstanceScaleBaseMapper;
import com.instancescale.template.persistence.po.UserActionLogPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户操作日志 Mapper。
 */
@Mapper
public interface UserActionLogPoMapper extends InstanceScaleBaseMapper<UserActionLogPo> {
}
