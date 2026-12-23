package com.instancescale.template.converter;

import com.instancescale.template.dto.res.user.UserApiResDTO;
import com.instancescale.template.dto.res.user.UserFeignResDTO;
import com.instancescale.template.persistence.po.UserPo;

import java.util.List;

/**
 * 用户持久化对象到响应 DTO 的转换器。
 * <p>只做字段映射，不访问数据库、不执行业务规则。</p>
 */
public interface UserResConverter {

    UserApiResDTO po2ApiDto(UserPo po);

    List<UserApiResDTO> poList2ApiDtoList(List<UserPo> poList);

    UserFeignResDTO po2FeignDto(UserPo po);

    List<UserFeignResDTO> poList2FeignDtoList(List<UserPo> poList);
}
