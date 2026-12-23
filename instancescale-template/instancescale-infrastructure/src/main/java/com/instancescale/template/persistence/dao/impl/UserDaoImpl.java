package com.instancescale.template.persistence.dao.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.instancescale.template.persistence.dao.UserDao;
import com.instancescale.template.persistence.mapper.UserPoMapper;
import com.instancescale.template.persistence.po.UserPo;
import org.springframework.stereotype.Repository;

/**
 * 用户数据访问实现。
 * <p>只按条件查询 {@code template_user}，不抛业务异常、不编排用例。</p>
 */
@Repository
public class UserDaoImpl extends ServiceImpl<UserPoMapper, UserPo> implements UserDao {

    @Override
    public boolean existsByPhone(String phone) {
        return count(new LambdaQueryWrapper<UserPo>().eq(UserPo::getPhone, phone)) > 0;
    }

    @Override
    public boolean existsByPhoneHash(String phoneHash) {
        return count(new LambdaQueryWrapper<UserPo>().eq(UserPo::getPhoneHash, phoneHash)) > 0;
    }

    @Override
    public boolean existsByNickname(String nickname) {
        return count(new LambdaQueryWrapper<UserPo>().eq(UserPo::getNickname, nickname)) > 0;
    }

    @Override
    public boolean existsByEmail(String email) {
        return count(new LambdaQueryWrapper<UserPo>().eq(UserPo::getEmail, email)) > 0;
    }

    @Override
    public boolean existsByEmailHash(String emailHash) {
        return count(new LambdaQueryWrapper<UserPo>().eq(UserPo::getEmailHash, emailHash)) > 0;
    }

    @Override
    public UserPo getByUserNo(String userNo) {
        return getOne(new LambdaQueryWrapper<UserPo>().eq(UserPo::getUserNo, userNo).last("LIMIT 1"));
    }

    @Override
    public UserPo getByPhone(String phone) {
        return getOne(new LambdaQueryWrapper<UserPo>().eq(UserPo::getPhone, phone).last("LIMIT 1"));
    }

    @Override
    public UserPo getByPhoneHash(String phoneHash) {
        return getOne(new LambdaQueryWrapper<UserPo>().eq(UserPo::getPhoneHash, phoneHash).last("LIMIT 1"));
    }

    @Override
    public UserPo getByEmail(String email) {
        return getOne(new LambdaQueryWrapper<UserPo>().eq(UserPo::getEmail, email).last("LIMIT 1"));
    }

    @Override
    public UserPo getByEmailHash(String emailHash) {
        return getOne(new LambdaQueryWrapper<UserPo>().eq(UserPo::getEmailHash, emailHash).last("LIMIT 1"));
    }
}
