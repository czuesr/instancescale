package com.instancescale.template.service.domain;

import com.baomidou.mybatisplus.spring.service.IService;
import com.instancescale.template.persistence.po.UserPo;

/**
 * 用户领域服务。
 * <p>面向 {@link UserPo} 提供领域操作（含手机号判重），不处理 HTTP 与消息。</p>
 */
public interface UserDomainService extends IService<UserPo> {
    boolean existsByPhone(String phone);

    boolean existsByNickname(String nickname);

    boolean existsByEmail(String email);

    UserPo getByUserNo(String userNo);

    UserPo getByPhone(String phone);

    UserPo getByEmail(String email);
}
