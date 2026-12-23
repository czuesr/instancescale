package com.instancescale.template.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.instancescale.template.persistence.po.ProductPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 商品 Mapper 接口
 * <p>
 * 继承 MyBatis-Plus 的 BaseMapper，获得基础 CRUD 能力。
 * 可以在 XML 或注解中定义自定义 SQL。
 * </p>
 * <p>
 * 使用 @Mapper 注解标记，由 MyBatis-Plus 自动扫描并注册。
 * </p>
 *
 * @author instancescale-template
 */
@Mapper
public interface ProductPoMapper extends BaseMapper<ProductPo> {

    // MyBatis-Plus 的 BaseMapper 已提供以下方法：
    // insert, deleteById, updateById, selectById, selectList 等
    // 如需自定义查询，可在 resources/mapper/ProductPoMapper.xml 中定义
}
