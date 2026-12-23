package com.instancescale.template.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.instancescale.model.mybatis.mapper.InstanceScaleBaseMapper;
import com.instancescale.template.persistence.po.UserPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 用户表 MyBatis Mapper。
 * <p>只绑定 {@link UserPo} 与表映射，查询条件由调用方组装。</p>
 */
@Mapper
public interface UserPoMapper extends InstanceScaleBaseMapper<UserPo> {

    /** 迁移任务需要覆盖已注销行，避免明文残留。 */
    @InterceptorIgnore(others = "logicDelete@true")
    @Select("SELECT id, phone, phone_hash, email, email_hash, deleted FROM template_user ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    List<UserPo> selectSensitiveBatch(@Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(others = "logicDelete@true")
    @Update("UPDATE template_user SET phone=#{phone}, phone_hash=#{phoneHash}, email=#{email}, email_hash=#{emailHash} WHERE id=#{id}")
    int updateSensitiveFields(UserPo user);
}
