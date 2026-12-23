package com.instancescale.template.persistence.dao;

import com.baomidou.mybatisplus.spring.service.IService;
import com.instancescale.template.persistence.po.UserPo;

/**
 * 用户数据访问契约。
 * <p>封装 {@link UserPo} 的持久化查询，不包含用例校验与事务边界。</p>
 */
public interface UserDao extends IService<UserPo> {
    boolean existsByPhone(String phone);

    boolean existsByPhoneHash(String phoneHash);

    boolean existsByNickname(String nickname);

    boolean existsByEmail(String email);

    boolean existsByEmailHash(String emailHash);

    UserPo getByUserNo(String userNo);

    UserPo getByPhone(String phone);

    UserPo getByPhoneHash(String phoneHash);

    UserPo getByEmail(String email);

    UserPo getByEmailHash(String emailHash);
}
