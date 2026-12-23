package com.instancescale.model.api.request;

import java.io.Serial;
import java.io.Serializable;

/**
 * 基础查询参数类，所有查询条件的父类。
 * <p>
 * 提供序列化支持，子类可继承此类并添加自定义查询字段。
 * 作为查询参数的统一基类，便于框架层面进行通用处理（如参数校验、日志记录等）。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 继承BaseQuery实现自定义查询
 * public class UserQuery extends BaseQuery {
 *     private String username;
 *     private Integer status;
 * }
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/21  1:32
 */
public class BaseQuery implements Serializable {

    /**
     * 序列化版本号，用于保证序列化和反序列化的兼容性。
     */
    @Serial
    private static final long serialVersionUID = -680882617076882807L;
}
