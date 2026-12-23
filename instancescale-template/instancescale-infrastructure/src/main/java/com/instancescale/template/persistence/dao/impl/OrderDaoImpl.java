package com.instancescale.template.persistence.dao.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.instancescale.template.persistence.dao.OrderDao;
import com.instancescale.template.persistence.mapper.OrderPoMapper;
import com.instancescale.template.persistence.po.OrderPo;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 订单 DAO 实现
 * <p>
 * 继承 ServiceImpl，实现 OrderDao 接口。
 * ServiceImpl 封装了 MyBatis-Plus 的 BaseMapper，提供基础 CRUD 实现。
 * </p>
 * <p>
 * 自定义查询通过 LambdaQueryWrapper 构建查询条件，类型安全且简洁。
 * </p>
 *
 * @author instancescale-template
 */
@Repository
public class OrderDaoImpl extends ServiceImpl<OrderPoMapper, OrderPo> implements OrderDao {

    /**
     * 根据订单编号查询订单
     *
     * @param orderNo 订单编号
     * @return 订单PO
     */
    @Override
    public OrderPo getByOrderNo(String orderNo) {
        LambdaQueryWrapper<OrderPo> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(OrderPo::getOrderNo, orderNo);
        return getOne(wrapper);
    }

    /**
     * 根据用户编号查询订单列表
     *
     * @param userNo 用户编号
     * @return 订单列表
     */
    @Override
    public List<OrderPo> listByUserNo(String userNo) {
        LambdaQueryWrapper<OrderPo> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(OrderPo::getUserNo, userNo)
               .orderByDesc(OrderPo::getCreateTime);
        return list(wrapper);
    }

    @Override
    public boolean casStatus(Long id, String userNo, int fromStatus, int toStatus) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        LambdaUpdateWrapper<OrderPo> wrapper = new LambdaUpdateWrapper<OrderPo>()
                .eq(OrderPo::getId, id)
                .eq(OrderPo::getUserNo, userNo)
                .eq(OrderPo::getStatus, fromStatus)
                .set(OrderPo::getStatus, toStatus)
                .set(OrderPo::getModifyTime, now);
        if (toStatus == 2) {
            wrapper.set(OrderPo::getPayTime, now);
        } else if (toStatus == 3) {
            wrapper.set(OrderPo::getDeliverTime, now);
        } else if (toStatus == 4) {
            wrapper.set(OrderPo::getCompleteTime, now);
        }
        return update(wrapper);
    }
}
