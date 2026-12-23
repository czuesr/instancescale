package com.instancescale.template.persistence.dao;

import com.baomidou.mybatisplus.spring.service.IService;
import com.instancescale.template.persistence.po.OrderPo;

/**
 * 订单 DAO 接口
 * <p>
 * 继承 IService 接口，获得 Service 层的 CRUD 能力。
 * IService 封装了 MyBatis-Plus 的 BaseMapper，提供更简洁的 API。
 * </p>
 * <p>
 * 推荐在 Service 层使用此接口，而非直接使用 Mapper。
 * </p>
 *
 * @author instancescale-template
 */
public interface OrderDao extends IService<OrderPo> {

    // IService 提供以下常用方法：
    // save(entity) - 新增
    // saveBatch(list) - 批量新增
    // removeById(id) - 根据ID删除
    // updateById(entity) - 根据ID更新
    // getById(id) - 根据ID查询
    // list() - 查询列表
    // page(page) - 分页查询
    // count() - 统计数量

    /**
     * 根据订单编号查询订单
     *
     * @param orderNo 订单编号
     * @return 订单PO
     */
    OrderPo getByOrderNo(String orderNo);

    /**
     * 根据用户编号查询订单列表
     *
     * @param userNo 用户编号
     * @return 订单列表
     */
    java.util.List<OrderPo> listByUserNo(String userNo);

    /**
     * 按当前用户与期望状态做 CAS 更新，成功返回 true。
     *
     * @param id         订单 ID
     * @param userNo     当前用户
     * @param fromStatus 期望的当前状态
     * @param toStatus   目标状态
     * @return 是否恰好更新一行
     */
    boolean casStatus(Long id, String userNo, int fromStatus, int toStatus);
}
