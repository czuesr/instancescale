package com.instancescale.template.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.instancescale.template.persistence.po.LocalMessagePo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 本地消息表 Mapper。
 */
@Mapper
public interface LocalMessagePoMapper extends BaseMapper<LocalMessagePo> {
}
