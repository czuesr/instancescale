package com.instancescale.template.persistence.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.template.errorcode.TemplateErrorCode;
import com.instancescale.template.persistence.dao.UserDao;
import com.instancescale.template.persistence.po.UserPo;
import com.instancescale.template.persistence.service.UserPoService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 用户持久化服务实现。
 */
@Service
@RequiredArgsConstructor
public class UserPoServiceImpl implements UserPoService {

    private final UserDao userDao;

    @Override
    public List<UserPo> list() {
        return userDao.list();
    }

    @Override
    public UserPo getById(Long id) {
        return userDao.getById(id);
    }

    @Override
    public boolean save(UserPo po) {
        try {
            return userDao.save(po);
        } catch (DuplicateKeyException e) {
            throw new InstanceScaleException(TemplateErrorCode.USER_ALREADY_EXISTS);
        }
    }

    @Override
    public boolean updateById(UserPo po) {
        return userDao.updateById(po);
    }

    @Override
    public boolean removeById(UserPo po) {
        return userDao.removeById(po);
    }

    @Override
    public boolean removeByUserNo(String userNo) {
        LambdaQueryWrapper<UserPo> wrapper = new LambdaQueryWrapper<UserPo>()
                .eq(UserPo::getUserNo, userNo);
        return userDao.getBaseMapper().delete(wrapper) > 0;
    }

    @Override
    public int countByUserNo(String userNo) {
        LambdaQueryWrapper<UserPo> wrapper = new LambdaQueryWrapper<UserPo>()
                .eq(UserPo::getUserNo, userNo);
        Long count = userDao.getBaseMapper().selectCount(wrapper);
        return count != null ? count.intValue() : 0;
    }
}
