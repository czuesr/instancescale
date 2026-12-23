package com.instancescale.template.persistence.dao.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.instancescale.template.persistence.dao.ProductDao;
import com.instancescale.template.persistence.mapper.ProductPoMapper;
import com.instancescale.template.persistence.po.ProductPo;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 商品 DAO 实现
 * <p>
 * 继承 ServiceImpl，实现 ProductDao 接口。
 * ServiceImpl 封装了 MyBatis-Plus 的 BaseMapper，提供基础 CRUD 实现。
 * </p>
 * <p>
 * 自定义查询通过 LambdaQueryWrapper / LambdaUpdateWrapper 构建查询条件。
 * </p>
 *
 * @author instancescale-template
 */
@Repository
public class ProductDaoImpl extends ServiceImpl<ProductPoMapper, ProductPo> implements ProductDao {

    /**
     * 根据商品编号查询商品
     *
     * @param productNo 商品编号
     * @return 商品PO
     */
    @Override
    public ProductPo getByProductNo(String productNo) {
        LambdaQueryWrapper<ProductPo> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ProductPo::getProductNo, productNo);
        return getOne(wrapper);
    }

    /**
     * 根据分类查询商品列表
     *
     * @param category 商品分类
     * @return 商品列表
     */
    @Override
    public List<ProductPo> listByCategory(String category) {
        LambdaQueryWrapper<ProductPo> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ProductPo::getCategory, category)
               .orderByAsc(ProductPo::getSortOrder);
        return list(wrapper);
    }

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
    @Override
    public boolean updateStock(Long productId, int quantity) {
        LambdaUpdateWrapper<ProductPo> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(ProductPo::getId, productId);
        if (quantity < 0) {
            // 扣减时库存必须足够；库存归零后标记售罄
            wrapper.ge(ProductPo::getStock, Math.abs(quantity));
            wrapper.setSql("stock = stock + (" + quantity + "), status = CASE WHEN stock + (" + quantity
                    + ") <= 0 THEN 3 ELSE status END");
            wrapper.set(ProductPo::getModifyTime, OffsetDateTime.now(ZoneOffset.UTC));
        } else if (quantity > 0) {
            wrapper.setSql("stock = stock + " + quantity
                    + ", status = CASE WHEN status = 3 THEN 1 ELSE status END");
            wrapper.set(ProductPo::getModifyTime, OffsetDateTime.now(ZoneOffset.UTC));
        } else {
            return true;
        }
        return update(wrapper);
    }
}
