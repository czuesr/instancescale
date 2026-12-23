package com.instancescale.model.po;

/**
 * 持久化对象（Persistent Object）标记接口。
 * <p>
 * 所有数据库实体类都应实现此接口，用于在框架层面标识持久化对象类型。
 * 可用于泛型约束、类型判断、AOP 切面匹配等场景。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 实体类实现IPo接口
 * public class UserPO implements IPo {
 *     private Long id;
 *     private String username;
 * }
 *
 * // 在通用方法中使用泛型约束
 * public &lt;T extends IPo&gt; void save(T entity) { ... }
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/21  1:43
 */
public interface IPo {
}
