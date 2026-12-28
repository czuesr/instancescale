package com.instancescale.common.config;

import com.baomidou.mybatisplus.autoconfigure.ConfigurationCustomizer;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.instancescale.common.handler.DefaultMetaObjectHandler;
import com.instancescale.model.handler.UtcOffsetDateTimeTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

import java.time.OffsetDateTime;

/**
 * MyBatis-Plus 自动配置类。
 * <p>
 * 当 classpath 中存在 {@link MetaObjectHandler}（即引入了 MyBatis-Plus 依赖）时自动生效，
 * 注册默认的自动填充处理器 {@link DefaultMetaObjectHandler}。
 * </p>
 * <p>
 * 本配置确保在插入和更新数据库记录时，自动填充审计字段（创建人、修改人、创建时间、修改时间），
 * 无需每个业务模块手动实现填充逻辑。
 * </p>
 *
 * <h3>生效条件</h3>
 * <ul>
 *   <li>classpath 中必须存在 MyBatis-Plus 的 {@code MetaObjectHandler} 类</li>
 *   <li>容器中不能已存在 {@link MetaObjectHandler} 类型的 Bean（可通过自定义 Bean 覆盖）</li>
 * </ul>
 *
 * <h3>覆盖方式</h3>
 * <p>
 * 如需自定义填充逻辑，只需在应用中声明一个 {@link MetaObjectHandler} 类型的 Bean 即可，
 * Spring 会因 {@link ConditionalOnMissingBean} 条件而不加载本默认配置。
 * </p>
 *
 * @author InstanceScale
 * @see DefaultMetaObjectHandler
 * @see com.baomidou.mybatisplus.annotation.TableField
 */
@AutoConfiguration
@ConditionalOnClass(MetaObjectHandler.class)
public class MybatisAutoConfiguration {

    /**
     * 创建默认的 MyBatis-Plus 自动填充处理器 Bean。
     * <p>
     * 当容器中不存在 {@link MetaObjectHandler} 类型的 Bean 时创建。
     * 该处理器在 INSERT 操作时自动填充创建人信息和时间戳，
     * 在 UPDATE 操作时自动填充修改人信息和修改时间。
     * </p>
     *
     * @return {@link DefaultMetaObjectHandler} 实例
     */
    @Bean
    @ConditionalOnMissingBean
    public MetaObjectHandler defaultMetaObjectHandler() {
        return new DefaultMetaObjectHandler();
    }

    /**
     * 将 {@link OffsetDateTime} 按 UTC 读写 timestamp / timestamptz 列。
     */
    @Bean
    @ConditionalOnClass({ConfigurationCustomizer.class, UtcOffsetDateTimeTypeHandler.class})
    public ConfigurationCustomizer utcOffsetDateTimeCustomizer() {
        return configuration -> {
            UtcOffsetDateTimeTypeHandler handler = new UtcOffsetDateTimeTypeHandler();
            configuration.getTypeHandlerRegistry().register(OffsetDateTime.class, handler);
            configuration.getTypeHandlerRegistry().register(OffsetDateTime.class, JdbcType.TIMESTAMP, handler);
            configuration.getTypeHandlerRegistry().register(OffsetDateTime.class, JdbcType.TIMESTAMP_WITH_TIMEZONE, handler);
            configuration.getTypeHandlerRegistry().register(OffsetDateTime.class, JdbcType.OTHER, handler);
        };
    }
}
