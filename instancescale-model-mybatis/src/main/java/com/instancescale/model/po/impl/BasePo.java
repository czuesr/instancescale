package com.instancescale.model.po.impl;

import com.baomidou.mybatisplus.annotation.*;
import com.instancescale.model.po.IPo;
import lombok.*;
import lombok.experimental.SuperBuilder;
import java.time.OffsetDateTime;

/**
 * 所有持久化对象（PO）的基类。
 * <p>
 * 提供通用的审计字段（创建人、修改人、时间）、乐观锁版本号和逻辑删除标记。
 * 所有业务实体类应继承此基类，子类使用 {@link SuperBuilder} 注解即可通过 Builder 模式构建。
 * </p>
 *
 * <h3>MyBatis-Plus 集成说明：</h3>
 * <ul>
 *   <li>主键策略 {@link IdType#ASSIGN_ID}：使用雪花算法生成分布式唯一 ID，无需数据库自增</li>
 *   <li>审计字段通过 {@link FieldFill} 由 MyBatis-Plus 自动填充，无需手动赋值</li>
 *   <li>乐观锁通过 {@link Version} 注解，由 MyBatis-Plus 在 UPDATE 时自动追加 WHERE version=? AND set version=version+1</li>
 *   <li>逻辑删除通过 {@link TableLogic} 注解，所有 DELETE 操作自动转为 UPDATE deleted=true</li>
 * </ul>
 *
 * <h3>使用示例：</h3>
 * <pre>{@code
 * // 继承基类
 * public class UserPo extends BasePo {
 *     private String name;
 * }
 *
 * // 构建实体（使用 Lombok SuperBuilder）
 * UserPo user = UserPo.builder().name("张三").build();
 * // id、createTime、version、deleted 等字段由 MyBatis-Plus 自动填充
 * }</pre>
 *
 * @see IPo
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class BasePo implements IPo {

    // ==================== 数据库列名常量 ====================
    // 以下常量用于 MyBatis XML、Lambda 表达式、Wrapper 查询等场景，避免硬编码字符串

    /** 主键列名，对应数据库字段 "id" */
    public static final String ID = "id";
    /** 创建人用户编号列名 */
    public static final String CREATE_USER_NO = "create_user_no";
    /** 创建人用户昵称列名 */
    public static final String CREATE_USER_NICK_NAME = "create_user_nickname";
    /** 创建人管理员工号列名 */
    public static final String CREATE_EMPLOYEE_NUMBER = "create_employee_number";
    /** 创建人管理员姓名列名 */
    public static final String CREATE_EMPLOYEE_NAME = "create_employee_name";
    /** 创建时间列名 */
    public static final String CREATE_TIME = "create_time";
    /** 修改人用户编号列名 */
    public static final String MODIFY_USER_NO = "modify_user_no";
    /** 修改人用户昵称列名 */
    public static final String MODIFY_USER_NICKNAME = "modify_user_nickname";
    /** 修改人管理员工号列名 */
    public static final String MODIFY_EMPLOYEE_NUMBER = "modify_employee_number";
    /** 修改人管理员姓名列名 */
    public static final String MODIFY_EMPLOYEE_NAME = "modify_employee_name";
    /** 修改时间列名 */
    public static final String MODIFY_TIME = "modify_time";
    /** 乐观锁版本号列名，用于并发控制 */
    public static final String VERSION = "version";
    /** 逻辑删除标记列名 */
    public static final String DELETED = "deleted";


    // ==================== 实体字段 ====================

    /**
     * 主键 ID。
     * <p>
     * 使用雪花算法（Snowflake）自动生成分布式唯一 ID，数据库类型为 BIGINT。
     * 插入时由 MyBatis-Plus 自动赋值，无需手动设置。
     * </p>
     */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    protected Long id;

    /**
     * 创建人用户编号。
     * <p>
     * 记录业务用户的编号，在 INSERT 时由 MyBatis-Plus 自动填充。
     * 需要配合 {@link com.baomidou.mybatisplus.core.handlers.MetaObjectHandler} 实现类使用。
     * </p>
     */
    @TableField(fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    protected String createUserNo;

    /**
     * 创建人用户昵称。
     * <p>
     * 记录业务用户的显示昵称，在 INSERT 时自动填充。
     * </p>
     */
    @TableField(fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    protected String createUserNickname;

    /**
     * 创建人管理员工号。
     * <p>
     * 记录管理人员的工号（如运营、客服等后台人员），在 INSERT 时自动填充。
     * 与用户编号区分：用户是前台使用者，管理员是后台操作者。
     * </p>
     */
    @TableField(fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    protected String createEmployeeNumber;

    /**
     * 创建人管理员姓名。
     * <p>
     * 记录管理人员的真实姓名，在 INSERT 时自动填充。
     * </p>
     */
    @TableField(fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    protected String createEmployeeName;

    /**
     * 创建时间。
     * <p>
     * 使用 {@link OffsetDateTime} 保存带时区的时间戳。
     * 仅在插入时填充（INSERT 策略为 NOT_NULL，即值为 null 时才填充）。
     * 更新时永不回写，避免 {@code updateById} 把带时区时间再次写入 timestamp 列造成偏移。
     * </p>
     */
    @TableField(insertStrategy = FieldStrategy.NOT_NULL, updateStrategy = FieldStrategy.NEVER, fill = FieldFill.INSERT)
    protected OffsetDateTime createTime;

    /**
     * 修改人用户编号。
     * <p>
     * 在 INSERT 和 UPDATE 时都会自动填充，记录最后操作的业务用户编号。
     * </p>
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    protected String modifyUserNo;

    /**
     * 修改人用户昵称。
     * <p>
     * 在 INSERT 和 UPDATE 时都会自动填充。
     * </p>
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    protected String modifyUserNickname;

    /**
     * 修改人管理员工号。
     * <p>
     * 在 INSERT 和 UPDATE 时都会自动填充。
     * </p>
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    protected String modifyEmployeeNumber;

    /**
     * 修改人管理员姓名。
     * <p>
     * 在 INSERT 和 UPDATE 时都会自动填充。
     * </p>
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    protected String modifyEmployeeName;

    /**
     * 修改时间。
     * <p>
     * 在 INSERT 和 UPDATE 时自动填充。
     * INSERT/UPDATE 由 {@code MetaObjectHandler} 填入 UTC 时间，避免 JVM 时区与数据库 now() 混用。
     * </p>
     */
    @TableField(fill = FieldFill.INSERT_UPDATE, insertStrategy = FieldStrategy.NOT_NULL)
    protected OffsetDateTime modifyTime;

    /**
     * 乐观锁版本号。
     * <p>
     * 用于实现乐观锁并发控制。每次 UPDATE 操作时，MyBatis-Plus 会自动：
     * <ol>
     *   <li>在 WHERE 条件中追加 {@code AND version = 当前值}</li>
     *   <li>在 SET 子句中追加 {@code version = version + 1}</li>
     * </ol>
     * 如果更新影响行数为 0，说明版本冲突（被其他线程修改），应用层需处理重试或提示用户。
     * </p>
     * <p>
     * 插入时不生成（insertStrategy = NEVER），由业务代码或数据库默认值初始化。
     * </p>
     */
    @Version
    @TableField(update = "%s+1", fill = FieldFill.UPDATE, insertStrategy = FieldStrategy.NEVER)
    protected Long version;

    /**
     * 逻辑删除标记。
     * <p>
     * 通过 {@link TableLogic} 注解启用逻辑删除：
     * <ul>
     *   <li>数据库中存储 {@code true/false}（或 1/0）</li>
     *   <li>查询时自动追加 {@code WHERE deleted = false}</li>
     *   <li>DELETE 操作自动转为 {@code UPDATE SET deleted = true}</li>
     *   <li>UPDATE 操作自动追加 {@code AND deleted = false}</li>
     * </ul>
     * 插入时不生成（insertStrategy = NEVER），默认值为 false（数据库默认）。
     * </p>
     */
    @TableLogic(value = "false", delval = "true")
    @TableField(insertStrategy = FieldStrategy.NEVER)
    protected Boolean deleted;
}
