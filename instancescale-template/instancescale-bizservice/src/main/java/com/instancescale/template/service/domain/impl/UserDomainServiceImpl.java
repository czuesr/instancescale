package com.instancescale.template.service.domain.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.instancescale.template.persistence.mapper.UserPoMapper;
import com.instancescale.template.persistence.po.UserPo;
import com.instancescale.template.service.domain.UserDomainService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 用户领域服务实现。
 * <p>组合 MyBatis-Plus 通用能力与 UserDao，不编排接口层用例。</p>
 */
@Service
@RequiredArgsConstructor
public class UserDomainServiceImpl extends ServiceImpl<UserPoMapper, UserPo> implements UserDomainService {

    private final com.instancescale.template.persistence.dao.UserDao userDao;
    private final com.instancescale.template.crypto.SensitiveFieldCodec codec;

    @Override
    public boolean existsByPhone(String phone) {
        return userDao.existsByPhoneHash(codec.hash(phone))
                || userDao.existsByPhoneHash(codec.legacyHash(phone))
                || userDao.existsByPhone(phone);
    }

    @Override
    public boolean existsByNickname(String nickname) {
        return userDao.existsByNickname(nickname);
    }

    @Override
    public boolean existsByEmail(String email) {
        return userDao.existsByEmailHash(codec.hash(email))
                || userDao.existsByEmailHash(codec.legacyHash(email))
                || userDao.existsByEmail(email);
    }

    @Override
    public UserPo getByUserNo(String userNo) {
        return userDao.getByUserNo(userNo);
    }

    @Override
    public UserPo getByPhone(String phone) {
        UserPo hashed = userDao.getByPhoneHash(codec.hash(phone));
        if (hashed != null) {
            return hashed;
        }
        UserPo legacy = userDao.getByPhoneHash(codec.legacyHash(phone));
        return legacy != null ? legacy : userDao.getByPhone(phone);
    }

    @Override
    public UserPo getByEmail(String email) {
        UserPo hashed = userDao.getByEmailHash(codec.hash(email));
        if (hashed != null) {
            return hashed;
        }
        UserPo legacy = userDao.getByEmailHash(codec.legacyHash(email));
        return legacy != null ? legacy : userDao.getByEmail(email);
    }
}
