package com.instancescale.template.persistence.dao;

import com.baomidou.mybatisplus.spring.service.IService;
import com.instancescale.template.persistence.po.ProductPo;

/**
 * 商品 DAO 接口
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
public interface ProductDao extends IService<ProductPo> {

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
     * 根据商品编号查询商品
     *
     * @param productNo 商品编号
     * @return 商品PO
     */
    ProductPo getByProductNo(String productNo);

    /**
     * 根据分类查询商品列表
     *
     * @param category 商品分类
     * @return 商品列表
     */
    java.util.List<ProductPo> listByCategory(String category);

    /**
     * 更新商品库存
     * <p>
     * 演示乐观锁更新：
     * - 使用 SQL 条件更新，避免并发问题
     * - 更新失败时返回 false
     * </p>
     *
     * @param productId 商品ID
     * @param quantity  库存变化量（正数增加，负数减少）
     * @return 是否更新成功
     */
    boolean updateStock(Long productId, int quantity);
}
