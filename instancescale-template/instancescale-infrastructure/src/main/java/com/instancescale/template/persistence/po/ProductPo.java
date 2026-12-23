package com.instancescale.template.persistence.po;

import com.baomidou.mybatisplus.annotation.TableName;
import com.instancescale.model.po.impl.BasePo;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 商品持久化对象（PO）
 * <p>
 * 继承 BasePo 获得基础字段支持：
 * - 审计字段：create_user_no, create_time, modify_user_no, modify_time
 * - 乐观锁：version
 * - 逻辑删除：deleted
 * </p>
 * <p>
 * 数据库表：template_product
 * </p>
 *
 * @author instancescale-template
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("template_product")
public class ProductPo extends BasePo {

    /**
     * 商品编号（业务唯一标识）
     */
    private String productNo;

    /**
     * 商品名称
     */
    private String productName;

    /**
     * 商品分类
     */
    private String category;

    /**
     * 商品价格
     */
    private BigDecimal price;

    /**
     * 库存数量
     */
    private Integer stock;

    /**
     * 商品状态: 1-上架 2-下架 3-售罄
     */
    private Integer status;

    /**
     * 商品描述
     */
    private String description;

    /**
     * 商品图片URL
     */
    private String imageUrl;

    /**
     * 排序号（用于商品展示排序）
     */
    private Integer sortOrder;

    /**
     * 上架时间
     */
    private OffsetDateTime shelfTime;

    /**
     * 下架时间
     */
    private OffsetDateTime unshelfTime;
}
