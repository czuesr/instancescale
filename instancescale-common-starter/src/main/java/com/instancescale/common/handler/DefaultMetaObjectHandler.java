package com.instancescale.common.handler;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.instancescale.common.context.UserContext;
import org.apache.commons.lang3.StringUtils;
import org.apache.ibatis.reflection.MetaObject;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * MyBatis-Plus 自动填充处理器的默认实现。
 * <p>
 * 在执行数据库插入（INSERT）和更新（UPDATE）操作时，自动填充以下审计字段：
 * </p>
 * <ul>
 *   <li><b>insertFill</b>：填充 createUserNo、createUserNickname、createTime、modifyTime</li>
 *   <li><b>updateFill</b>：填充 modifyUserNo、modifyUserNickname、modifyTime</li>
 * </ul>
 * <p>
 * 用户信息从 {@link UserContext} 线程上下文中获取。如果上下文为空或用户信息为空，
 * 则使用默认值（工号为 "SYSTEM"，昵称为 "系统"），确保字段不会为 null。
 * </p>
 *
 * <h3>使用方式</h3>
 * <p>
 * 在实体类的对应字段上添加 {@code @TableField(fill = FieldFill.INSERT)} 或
 * {@code @TableField(fill = FieldFill.INSERT_UPDATE)} 注解，配合本处理器即可实现自动填充。
 * </p>
 *
 * @author InstanceScale
 * @see UserContext
 * @see com.baomidou.mybatisplus.annotation.TableField
 */
public class DefaultMetaObjectHandler implements MetaObjectHandler {

    /**
     * 插入操作时的自动填充逻辑。
     * <p>自动填充创建人信息和时间戳字段。</p>
     *
     * @param metaObject MyBatis-Plus 的元对象，包含实体字段信息
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        // 填充创建人工号
        this.strictInsertFill(metaObject, "createUserNo", String.class, getCurrentUserNo());
        // 填充创建人昵称
        this.strictInsertFill(metaObject, "createUserNickname", String.class, getCurrentNickname());
        // 填充创建时间
        this.strictInsertFill(metaObject, "createTime", OffsetDateTime.class, utcNow());
        // 同时填充修改时间，保持一致性
        this.strictInsertFill(metaObject, "modifyTime", OffsetDateTime.class, utcNow());
        // 工号暂时没有对应的字段
//        this.strictInsertFill(metaObject, "createEmployeeNumber", String.class, getCurrentUser());
//        this.strictInsertFill(metaObject, "createEmployeeName", String.class, getCurrentUser());
    }

    /**
     * 更新操作时的自动填充逻辑。
     * <p>自动填充修改人信息和修改时间字段。</p>
     *
     * @param metaObject MyBatis-Plus 的元对象，包含实体字段信息
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        // 填充修改人工号
        this.strictInsertFill(metaObject, "modifyUserNo", String.class, getCurrentUserNo());
        // 填充修改人昵称
        this.strictInsertFill(metaObject, "modifyUserNickname", String.class, getCurrentNickname());
        // 填充修改时间
        this.strictInsertFill(metaObject, "modifyTime", OffsetDateTime.class, utcNow());
        // updateFill 使用 strictInsertFill 在字段已有值时不会覆盖；强制写入 UTC 修改时间
        this.setFieldValByName("modifyTime", utcNow(), metaObject);
        // 工号暂时没有对应的字段
//        this.strictInsertFill(metaObject, "modifyEmployeeNumber", String.class, getCurrentUser());
//        this.strictInsertFill(metaObject, "modifyEmployeeName", String.class, getCurrentUser());
    }

    /**
     * 获取当前登录用户的工号。
     * <p>
     * 从 {@link UserContext} 线程上下文中获取当前用户信息。
     * 如果上下文为空或工号为空白字符串，则返回默认值 "SYSTEM"。
     * </p>
     *
     * @return 当前用户工号，或默认值 "SYSTEM"
     */
    static OffsetDateTime utcNow() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    String getCurrentUserNo() {
        UserContext userContext = UserContext.get();
        if (userContext != null && StringUtils.isNotBlank(userContext.getUserNo())) {
            return userContext.getUserNo();
        }
        return "SYSTEM";
    }

    /**
     * 获取当前登录用户的昵称。
     * <p>
     * 从 {@link UserContext} 线程上下文中获取当前用户信息。
     * 如果上下文为空或昵称为空白字符串，则返回默认值 "系统"。
     * </p>
     *
     * @return 当前用户昵称，或默认值 "系统"
     */
    String getCurrentNickname() {
        UserContext userContext = UserContext.get();
        if (userContext != null && StringUtils.isNotBlank(userContext.getNickname())) {
            return userContext.getNickname();
        }
        return "系统";
    }
}
