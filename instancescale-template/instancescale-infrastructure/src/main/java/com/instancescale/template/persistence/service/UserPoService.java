package com.instancescale.template.persistence.service;

import com.instancescale.template.persistence.po.UserPo;

import java.util.List;

/**
 * 用户持久化服务接口。
 */
public interface UserPoService {

    List<UserPo> list();

    UserPo getById(Long id);

    boolean save(UserPo po);

    boolean updateById(UserPo po);

    boolean removeById(UserPo po);

    boolean removeByUserNo(String userNo);

    int countByUserNo(String userNo);
}
