package com.instancescale.template.config;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.incrementer.DefaultIdentifierGenerator;
import com.baomidou.mybatisplus.core.injector.ISqlInjector;
import com.baomidou.mybatisplus.extension.MybatisMapWrapperFactory;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.instancescale.model.mybatis.injector.ExtSqlInjector;
import com.instancescale.common.handler.DefaultMetaObjectHandler;
import com.instancescale.model.handler.UtcOffsetDateTimeTypeHandler;
import com.instancescale.rocketmq.handler.LocalMessageStatusEnumTypeHandler;
import com.instancescale.template.handler.ChannelEnumTypeHandler;
import com.instancescale.template.handler.UserStatusEnumTypeHandler;
import com.instancescale.template.handler.UserTypeEnumTypeHandler;
import lombok.RequiredArgsConstructor;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.TypeHandler;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

import javax.sql.DataSource;
/**
 * MyBatis-Plus 配置。
 * <p>
 * 配置分页插件、乐观锁插件、审计字段自动填充、自定义类型处理器。
 * </p>
 */
@Configuration
@RequiredArgsConstructor
@MapperScan(
        basePackages = {"com.instancescale.template.persistence.mapper"},
        annotationClass = Mapper.class
)
public class MybatisConfig {

    private final DataSource dataSource;

    @Bean
    public DataSourceTransactionManager dataSourceTransactionManager() {
        return new DataSourceTransactionManager(dataSource);
    }

    @Bean
    public SqlSessionFactory sqlSessionFactory(ISqlInjector iSqlInjector) throws Exception {
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setTypeHandlers(typeHandlers());
        factory.setGlobalConfig(globalConfig(iSqlInjector));
        factory.setConfiguration(mybatisConfiguration());
        factory.setMapperLocations(
                new PathMatchingResourcePatternResolver().getResources("classpath:mapper/**/*.xml"));
        SqlSessionFactory sqlSessionFactory = factory.getObject();
        UtcOffsetDateTimeTypeHandler utcHandler = new UtcOffsetDateTimeTypeHandler();
        sqlSessionFactory.getConfiguration().getTypeHandlerRegistry()
                .register(java.time.OffsetDateTime.class, utcHandler);
        sqlSessionFactory.getConfiguration().getTypeHandlerRegistry()
                .register(java.time.OffsetDateTime.class, org.apache.ibatis.type.JdbcType.TIMESTAMP, utcHandler);
        sqlSessionFactory.getConfiguration().getTypeHandlerRegistry()
                .register(java.time.OffsetDateTime.class, org.apache.ibatis.type.JdbcType.TIMESTAMP_WITH_TIMEZONE, utcHandler);
        sqlSessionFactory.getConfiguration().getTypeHandlerRegistry()
                .register(java.time.OffsetDateTime.class, org.apache.ibatis.type.JdbcType.OTHER, utcHandler);
        return sqlSessionFactory;
    }

    private TypeHandler<?>[] typeHandlers() {
        return new TypeHandler[]{
                new ChannelEnumTypeHandler(),
                new UserStatusEnumTypeHandler(),
                new UserTypeEnumTypeHandler(),
                new LocalMessageStatusEnumTypeHandler(),
                new UtcOffsetDateTimeTypeHandler()
        };
    }

    private MybatisConfiguration mybatisConfiguration() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor();
        pagination.setMaxLimit(200L);
        interceptor.addInnerInterceptor(pagination);
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());

        MybatisConfiguration config = new MybatisConfiguration();
        config.addInterceptor(interceptor);
        config.setObjectWrapperFactory(new MybatisMapWrapperFactory());
        return config;
    }

    private GlobalConfig globalConfig(ISqlInjector iSqlInjector) {
        GlobalConfig config = new GlobalConfig();
        config.setMetaObjectHandler(new DefaultMetaObjectHandler());
        config.setSqlInjector(iSqlInjector);
        config.setIdentifierGenerator(new DefaultIdentifierGenerator(workerId(), datacenterId()));
        return config;
    }

    /** 多实例必须配置不同 worker，避免雪花 ID 冲突。取值 0-31。 */
    private static long workerId() {
        return boundedId(System.getenv("INSTANCESCALE_WORKER_ID"), derivedWorkerId());
    }

    private static long datacenterId() {
        return boundedId(System.getenv("INSTANCESCALE_DATACENTER_ID"), 1L);
    }

    private static long boundedId(String raw, long fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Math.floorMod(Long.parseLong(raw.trim()), 32);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    /** 未配置 worker 时用主机名和进程号打散，降低本机多开冲突。 */
    private static long derivedWorkerId() {
        String host = "localhost";
        try {
            host = java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception ignored) {
            // 主机名不可用时退回 localhost
        }
        long pid = ProcessHandle.current().pid();
        return Math.floorMod(java.util.Objects.hash(host, pid), 32);
    }

    @Bean
    public ISqlInjector iSqlInjector() {
        return new ExtSqlInjector();
    }
}
