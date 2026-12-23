package com.instancescale.model.mybatis.injector;

import com.baomidou.mybatisplus.core.injector.AbstractMethod;
import com.baomidou.mybatisplus.core.injector.DefaultSqlInjector;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import org.apache.ibatis.session.Configuration;

import java.util.List;

/**
 * InstanceScale 扩展 SQL 注入器。
 * <p>
 * 继承 MyBatis-Plus 的 {@link DefaultSqlInjector}，作为项目中所有 Mapper 方法注入的扩展点。
 * MyBatis-Plus 在启动时会扫描所有 Mapper 接口，并调用此注入器的 {@link #getMethodList} 方法
 * 获取需要注入的 SQL 方法列表，然后自动生成对应的 XML 映射文件。
 * </p>
 *
 * <h3>工作原理：</h3>
 * <ol>
 *   <li>MyBatis-Plus 启动时，扫描所有继承了 {@link com.baomidou.mybatisplus.core.mapper.BaseMapper} 的 Mapper 接口</li>
 *   <li>对每个 Mapper 调用 {@code SqlInjector.getMethodList(configuration, mapperClass, tableInfo)}</li>
 *   <li>注入器返回的 {@link AbstractMethod} 列表中的每个方法会被生成对应的 MappedStatement</li>
 *   <li>MappedStatement 注册到 MyBatis 的 Configuration 中，供 Mapper 调用时使用</li>
 * </ol>
 *
 * <h3>扩展方式：</h3>
 * <p>
 * 重写 {@link #getMethodList(Configuration, Class, TableInfo)} 方法，将自定义方法添加到返回列表中：
 * </p>
 * <pre>{@code
 * public class CustomSqlInjector extends ExtSqlInjector {
 *     @Override
 *     public List<AbstractMethod> getMethodList(Configuration configuration, Class<?> mapperClass, TableInfo tableInfo) {
 *         List<AbstractMethod> methods = super.getMethodList(configuration, mapperClass, tableInfo);
 *         // 添加自定义批量插入方法
 *         methods.add(new InsertBatchSomeColumn());
 *         // 添加自定义逻辑删除全部方法
 *         methods.add(new DeleteAllMethod());
 *         return methods;
 *     }
 * }
 *
 * // 在配置类中注册自定义注入器
 * @Bean
 * public ISqlInjector sqlInjector() {
 *     return new CustomSqlInjector();
 * }
 * }</pre>
 *
 * <h3>配置方式：</h3>
 * <p>
 * 在 application.yml 中指定注入器：
 * </p>
 * <pre>{@code
 * mybatis-plus:
 *   global-config:
 *     sql-injector: com.instancescale.model.mybatis.injector.ExtSqlInjector
 * }</pre>
 *
 * @author InstanceScale
 * @see DefaultSqlInjector
 * @see AbstractMethod
 */
public class ExtSqlInjector extends DefaultSqlInjector {

    /**
     * 获取需要注入到 Mapper 中的 SQL 方法列表。
     * <p>
     * 默认实现直接调用父类 {@link DefaultSqlInjector#getMethodList}，返回 MyBatis-Plus
     * 内置的标准 CRUD 方法（selectById、selectList、insert、updateById、deleteById 等）。
     * </p>
     * <p>
     * 子类可重写此方法，在 {@code super.getMethodList()} 返回的基础上追加自定义方法。
     * </p>
     *
     * @param configuration MyBatis Configuration
     * @param mapperClass Mapper 接口的 Class 对象
     * @param tableInfo   实体对应的表元数据信息，包含表名、字段映射、主键信息等
     * @return 需要注入的 {@link AbstractMethod} 列表，列表中的每个元素对应一个 SQL 方法
     */
    @Override
    public List<AbstractMethod> getMethodList(Configuration configuration, Class<?> mapperClass, TableInfo tableInfo) {
        return super.getMethodList(configuration, mapperClass, tableInfo);
    }
}
