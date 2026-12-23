package com.instancescale.model.mybatis.mapper;

import com.baomidou.mybatisplus.core.enums.SqlMethod;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.Assert;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.core.toolkit.ReflectionKit;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.toolkit.SqlHelper;
import org.apache.ibatis.binding.MapperMethod;
import org.apache.ibatis.logging.Log;
import org.apache.ibatis.logging.LogFactory;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * InstanceScale 增强 Mapper 接口。
 * <p>
 * 在 MyBatis-Plus {@link BaseMapper} 基础上扩展了以下能力：
 * <ul>
 *   <li><b>分批 IN 查询</b>：自动将大量 ID/值拆分为多个 IN 子句分批执行，避免数据库 IN 参数上限（如 MySQL 默认 1000）导致 SQL 报错</li>
 *   <li><b>JDBC Batch 批量操作</b>：通过 JDBC Batch 模式批量插入/更新，减少数据库往返次数，提升写入性能</li>
 *   <li><b>通用分批处理</b>：提供自定义分批插入/更新的模板方法，适用于 XML 自定义 SQL 场景</li>
 * </ul>
 *
 * <h3>使用方式：</h3>
 * <pre>{@code
 * // 1. 定义 Mapper 接口继承 InstanceScaleBaseMapper
 * public interface UserPoMapper extends InstanceScaleBaseMapper<UserPo> {}
 *
 * // 2. 按字段分批查询
 * List<UserPo> users = userPoMapper.selectBatchByColumn(UserPo::getId, idList);
 *
 * // 3. 按主键分批查询
 * List<UserPo> users = userPoMapper.selectBatchByIds(idList);
 *
 * // 4. JDBC Batch 批量插入
 * userPoMapper.insertBatchByColumn(userList);
 *
 * // 5. JDBC Batch 批量更新
 * userPoMapper.updateBatchByIds(userList);
 * }</pre>
 *
 * @param <T> 实体类类型，必须对应数据库表
 */
public interface InstanceScaleBaseMapper<T> extends BaseMapper<T> {

    /** Mapper 级别日志记录器，用于分批操作的日志输出 */
    Log LOG = LogFactory.getLog(InstanceScaleBaseMapper.class);

    /**
     * IN 子句分批操作的默认每批大小。
     * <p>
     * 取值 500（MySQL IN 参数上限通常为 1000），留有安全余量，
     * 避免因参数占位符或其他条件导致 SQL 总长度超限。
     * </p>
     */
    int DEFAULT_BATCH_SIZE = 500;

    /**
     * JDBC Batch 批量操作的每批大小。
     * <p>
     * 取值 1000，适用于 JDBC 批处理场景。JDBC Batch 通过 addBatch + executeBatch
     * 在单次数据库往返中提交多条 SQL，比分批 IN 方式更高效。
     * </p>
     */
    int JDBC_BATCH_SIZE = 1000;

    // ==================== 分批 IN 查询 ====================

    /**
     * 按指定字段的 IN 条件分批查询。
     * <p>
     * 自动将 values 拆分为多个批次，每批执行一次 SELECT ... IN (...) 查询，
     * 最终合并所有批次的结果返回。
     * </p>
     *
     * @param <I>      字段值类型
     * @param column   Lambda 表达式指定查询字段，如 {@code UserPo::getId}
     * @param values   需要匹配的值集合
     * @return 匹配的所有实体列表，无结果时返回空列表
     */
    default <I> List<T> selectBatchByColumn(SFunction<T, I> column, Collection<I> values) {
        return selectBatchByColumn(column, values, DEFAULT_BATCH_SIZE);
    }

    /**
     * 按指定字段的 IN 条件分批查询，可自定义每批大小。
     * <p>
     * 内部使用 {@link Wrappers#lambdaQuery()} 构建 Lambda 条件，
     * 将 values 拆分后分批执行 selectList，最后合并结果。
     * </p>
     *
     * @param <I>       字段值类型
     * @param column    Lambda 表达式指定查询字段
     * @param values    需要匹配的值集合
     * @param batchSize 每批查询的最大参数数量，必须大于 0
     * @return 匹配的所有实体列表，无结果时返回空列表
     */
    default <I> List<T> selectBatchByColumn(SFunction<T, I> column, Collection<I> values, int batchSize) {
        return mergeSelectBatches(values, batchSize, batch ->
                selectList(Wrappers.<T>lambdaQuery().in(column, batch)));
    }

    /**
     * 按主键 ID 分批查询。
     * <p>
     * 功能等价于 {@link BaseMapper#selectBatchIds(Collection)}，但通过分批执行避免了
     * ID 数量过多时 MySQL 报 "Too many SQL variables" 错误。
     * </p>
     *
     * @param ids 主键 ID 集合
     * @return 匹配的所有实体列表，无结果时返回空列表
     */
    default List<T> selectBatchByIds(Collection<? extends Serializable> ids) {
        return selectBatchByIds(ids, DEFAULT_BATCH_SIZE);
    }

    /**
     * 按主键 ID 分批查询，可自定义每批大小。
     * <p>
     * 通过 {@link TableInfo#getKeyColumn()} 获取实体对应的主键列名，
     * 使用 QueryWrapper 构建非 Lambda 的 IN 条件。
     * </p>
     *
     * @param ids       主键 ID 集合
     * @param batchSize 每批查询的最大参数数量，必须大于 0
     * @return 匹配的所有实体列表，无结果时返回空列表
     */
    default List<T> selectBatchByIds(Collection<? extends Serializable> ids, int batchSize) {
        TableInfo tableInfo = requireTableInfo();
        return mergeSelectBatches(ids, batchSize, batch ->
                selectList(Wrappers.<T>query().in(tableInfo.getKeyColumn(), batch)));
    }

    // ==================== 分批删除 ====================

    /**
     * 按指定字段的 IN 条件分批删除。
     *
     * @param <I>    字段值类型
     * @param column Lambda 表达式指定删除条件字段
     * @param values 需要匹配的值集合
     * @return 所有批次累计影响的行数
     */
    default <I> int deleteBatchByColumn(SFunction<T, I> column, Collection<I> values) {
        return deleteBatchByColumn(column, values, DEFAULT_BATCH_SIZE);
    }

    /**
     * 按指定字段的 IN 条件分批删除，可自定义每批大小。
     *
     * @param <I>       字段值类型
     * @param column    Lambda 表达式指定删除条件字段
     * @param values    需要匹配的值集合
     * @param batchSize 每批删除的最大参数数量
     * @return 所有批次累计影响的行数
     */
    default <I> int deleteBatchByColumn(SFunction<T, I> column, Collection<I> values, int batchSize) {
        return sumBatches(values, batchSize, batch ->
                delete(Wrappers.<T>lambdaQuery().in(column, batch)));
    }

    /**
     * 按主键 ID 分批删除。
     *
     * @param ids 主键 ID 集合
     * @return 所有批次累计影响的行数
     */
    default int deleteBatchByIds(Collection<? extends Serializable> ids) {
        return deleteBatchByIds(ids, DEFAULT_BATCH_SIZE);
    }

    /**
     * 按主键 ID 分批删除，可自定义每批大小。
     *
     * @param ids       主键 ID 集合
     * @param batchSize 每批删除的最大参数数量
     * @return 所有批次累计影响的行数
     */
    default int deleteBatchByIds(Collection<? extends Serializable> ids, int batchSize) {
        TableInfo tableInfo = requireTableInfo();
        return sumBatches(ids, batchSize, batch ->
                delete(Wrappers.<T>query().in(tableInfo.getKeyColumn(), batch)));
    }

    // ==================== 自定义分批更新/插入（模板方法） ====================

    /**
     * 自定义分批更新，适用于 XML 中定义批量 UPDATE SQL 的场景。
     * <p>
     * 调用方提供一个 Function，接收一批值并执行自定义更新逻辑，返回受影响行数。
     * 此方法内部自动分批并累加每批的影响行数。
     * </p>
     *
     * @param <I>       值类型
     * @param values    需要分批处理的值集合
     * @param updateFn  自定义更新函数，参数为一批值，返回该批影响行数
     * @return 所有批次累计影响的行数
     */
    default <I> int updateBatchByColumn(Collection<I> values, Function<List<I>, Integer> updateFn) {
        return updateBatchByColumn(values, DEFAULT_BATCH_SIZE, updateFn);
    }

    /**
     * 自定义分批更新，可自定义每批大小。
     *
     * @param <I>       值类型
     * @param values    需要分批处理的值集合
     * @param batchSize 每批处理的最大参数数量
     * @param updateFn  自定义更新函数
     * @return 所有批次累计影响的行数
     */
    default <I> int updateBatchByColumn(Collection<I> values, int batchSize, Function<List<I>, Integer> updateFn) {
        return sumBatches(values, batchSize, updateFn);
    }

    /**
     * 自定义分批插入，适用于 XML 中定义批量 INSERT SQL 的场景。
     *
     * @param <E>       实体类型
     * @param values    需要分批插入的数据集合
     * @param insertFn  自定义插入函数，参数为一批数据，返回该批影响行数
     * @return 所有批次累计影响的行数
     */
    default <E> int insertBatchByColumn(Collection<E> values, Function<List<E>, Integer> insertFn) {
        return insertBatchByColumn(values, DEFAULT_BATCH_SIZE, insertFn);
    }

    /**
     * 自定义分批插入，可自定义每批大小。
     *
     * @param <E>       实体类型
     * @param values    需要分批插入的数据集合
     * @param batchSize 每批插入的最大参数数量
     * @param insertFn  自定义插入函数
     * @return 所有批次累计影响的行数
     */
    default <E> int insertBatchByColumn(Collection<E> values, int batchSize, Function<List<E>, Integer> insertFn) {
        return sumBatches(values, batchSize, insertFn);
    }

    // ==================== JDBC Batch 批量操作 ====================

    /**
     * JDBC Batch 批量插入。
     * <p>
     * 使用 MyBatis-Plus 的 {@link SqlHelper#executeBatch} 执行 JDBC 批处理：
     * <ol>
     *   <li>获取 SqlSession（使用 BATCH executor 类型）</li>
     *   <li>逐条调用 {@code sqlSession.insert(INSERT_ONE_STATEMENT, entity)}</li>
     *   <li>每 JDBC_BATCH_SIZE 条执行一次 flushStatements</li>
     *   <li>插入后自增主键 ID 会自动写回实体对象</li>
     * </ol>
     * </p>
     *
     * @param entityList 待插入的实体集合，不能为空
     * @return 是否全部插入成功
     */
    default boolean insertBatchByColumn(Collection<T> entityList) {
        if (entityList == null || entityList.isEmpty()) {
            return true;
        }
        Class<?> entityClass = entityClass();
        Class<?> mapperClass = mapperClass();
        return SqlHelper.executeBatch(GlobalConfigUtils.currentSessionFactory(entityClass), LOG, entityList, JDBC_BATCH_SIZE,
                (sqlSession, entity) -> sqlSession.insert(
                        SqlHelper.getSqlStatement(mapperClass, SqlMethod.INSERT_ONE), entity));
    }

    /**
     * @deprecated 已废弃，请使用 {@link #insertBatchByColumn(Collection)} 代替（修正拼写错误）。
     */
    @Deprecated
    default boolean insertBatchByColum(Collection<T> entityList) {
        return insertBatchByColumn(entityList);
    }

    /**
     * JDBC Batch 批量按 ID 更新。
     * <p>
     * 使用 MyBatis-Plus 的 {@link SqlHelper#executeBatch} 执行 JDBC 批处理。
     * 更新时 null 字段不会被更新（MyBatis-Plus 默认的 UPDATE_BY_ID 策略）。
     * </p>
     * <p>
     * 注意：此方法不支持乐观锁（version 字段），如需乐观锁请使用单条更新或自定义 SQL。
     * </p>
     *
     * @param entityList 待更新的实体集合，每个实体必须包含主键 ID
     * @return 是否全部更新成功
     */
    default boolean updateBatchByIds(Collection<T> entityList) {
        if (entityList == null || entityList.isEmpty()) {
            return true;
        }
        Class<?> entityClass = entityClass();
        Class<?> mapperClass = mapperClass();
        return SqlHelper.executeBatch(GlobalConfigUtils.currentSessionFactory(entityClass), LOG, entityList, JDBC_BATCH_SIZE,
                (sqlSession, entity) -> {
                    // 构造 MyBatis 参数映射，key 为 "entity"（对应 Mapper 方法的 @Param("entity")）
                    MapperMethod.ParamMap<T> param = new MapperMethod.ParamMap<>();
                    param.put(Constants.ENTITY, entity);
                    return sqlSession.update(SqlHelper.getSqlStatement(mapperClass, SqlMethod.UPDATE_BY_ID), param);
                });
    }

    // ==================== 内部工具方法 ====================

    /**
     * 分批执行查询并合并结果。
     * <p>
     * 流程：
     * <ol>
     *   <li>对 values 进行归一化（去 null、去重）</li>
     *   <li>如果归一化后的数量 ≤ batchSize，直接执行一次查询</li>
     *   <li>否则按 batchSize 拆分，逐批执行查询，合并所有结果</li>
     * </ol>
     * </p>
     *
     * @param <I>       输入值类型
     * @param <R>       查询结果类型
     * @param values    原始值集合
     * @param batchSize 每批大小
     * @param selectFn  查询函数，接收一批值，返回该批查询结果
     * @return 所有批次的合并结果列表
     */
    private static <I, R> List<R> mergeSelectBatches(Collection<I> values, int batchSize,
                                                     Function<List<I>, List<R>> selectFn) {
        List<I> normalized = normalize(values);
        if (normalized.isEmpty()) {
            return List.of();
        }
        // 数量未超批，直接单次查询，避免不必要的分批开销
        if (normalized.size() <= batchSize) {
            List<R> result = selectFn.apply(normalized);
            return result == null ? List.of() : result;
        }
        // 分批查询并合并结果
        List<R> merged = new ArrayList<>();
        for (List<I> batch : partition(normalized, batchSize)) {
            List<R> batchResult = selectFn.apply(batch);
            if (batchResult != null && !batchResult.isEmpty()) {
                merged.addAll(batchResult);
            }
        }
        return merged;
    }

    /**
     * 分批执行写操作（INSERT/UPDATE/DELETE）并累加影响行数。
     * <p>
     * 流程与 {@link #mergeSelectBatches} 类似，但累加的是每批操作返回的影响行数。
     * </p>
     *
     * @param <V>       输入值类型
     * @param values    原始值集合
     * @param batchSize 每批大小
     * @param batchFn   写操作函数，接收一批值，返回该批影响行数
     * @return 所有批次累计影响的总行数
     */
    private static <V> int sumBatches(Collection<V> values, int batchSize, Function<List<V>, Integer> batchFn) {
        List<V> normalized = normalize(values);
        if (normalized.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (List<V> batch : partition(normalized, batchSize)) {
            Integer affected = batchFn.apply(batch);
            total += affected == null ? 0 : affected;
        }
        return total;
    }

    /**
     * 将集合按指定大小拆分为多个子列表（分页/分区）。
     * <p>
     * 例如：list=[1,2,3,4,5], batchSize=2 → [[1,2],[3,4],[5]]
     * </p>
     *
     * @param <V>       元素类型
     * @param source    源集合
     * @param batchSize 每个子列表的最大元素数量，必须大于 0
     * @return 子列表的列表
     * @throws IllegalArgumentException 如果 batchSize ≤ 0
     */
    private static <V> List<List<V>> partition(Collection<V> source, int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize must be positive");
        }
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        // 如果已经是 List 则直接使用，否则转为 ArrayList 以支持 subList 操作
        List<V> list = source instanceof List<V> typedList ? typedList : new ArrayList<>(source);
        // 预计算分区数，避免频繁扩容
        List<List<V>> partitions = new ArrayList<>((list.size() + batchSize - 1) / batchSize);
        for (int i = 0; i < list.size(); i += batchSize) {
            partitions.add(new ArrayList<>(list.subList(i, Math.min(i + batchSize, list.size()))));
        }
        return partitions;
    }

    /**
     * 归一化集合：过滤 null 值并去重。
     * <p>
     * 在执行 IN 查询前调用，确保：
     * <ul>
     *   <li>不会因 null 值导致 SQL 异常</li>
     *   <li>不会因重复值导致不必要的 IN 参数膨胀</li>
     * </ul>
     * </p>
     *
     * @param <V>    元素类型
     * @param source 原始集合
     * @return 归一化后的不可变列表，空集合时返回 {@link List#of()}
     */
    private static <V> List<V> normalize(Collection<V> source) {
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        return source.stream().filter(Objects::nonNull).distinct().toList();
    }

    /**
     * 通过反射获取实体类的 Class 对象。
     * <p>
     * 使用 MyBatis-Plus 的 {@link ReflectionKit#getSuperClassGenericType} 从泛型签名中
     * 提取 BaseMapper<T> 的 T 类型参数。
     * </p>
     *
     * @return 实体类的 Class 对象
     */
    @SuppressWarnings("unchecked")
    private Class<T> entityClass() {
        return (Class<T>) ReflectionKit.getSuperClassGenericType(this.getClass(), BaseMapper.class, 0);
    }

    /**
     * 通过反射获取具体的 Mapper 接口类。
     * <p>
     * 遍历当前类实现的所有接口，找到继承自 BaseMapper 的那个接口（排除 BaseMapper 本身）。
     * 用于获取 Mapper 对应的 SQL Statement ID。
     * </p>
     *
     * @return 具体的 Mapper 接口 Class 对象
     * @throws IllegalStateException 如果无法解析 Mapper 接口
     */
    private Class<?> mapperClass() {
        for (Class<?> iface : this.getClass().getInterfaces()) {
            if (BaseMapper.class.isAssignableFrom(iface) && iface != BaseMapper.class) {
                return iface;
            }
        }
        throw new IllegalStateException("Cannot resolve mapper interface from " + this.getClass());
    }

    /**
     * 获取实体对应的 TableInfo 元数据。
     * <p>
     * 从 MyBatis-Plus 的 TableInfo 缓存中获取表信息，包含表名、主键列名、字段映射等。
     * </p>
     *
     * @return TableInfo 实例，不为 null
     * @throws AssertionError 如果找不到对应的 TableInfo（通常是因为实体类未正确配置）
     */
    private TableInfo requireTableInfo() {
        TableInfo tableInfo = TableInfoHelper.getTableInfo(entityClass());
        Assert.notNull(tableInfo, "error: can not execute. because can not find cache of TableInfo for entity!");
        return tableInfo;
    }
}