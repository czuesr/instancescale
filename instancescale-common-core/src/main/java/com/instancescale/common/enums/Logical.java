package com.instancescale.common.enums;

/**
 * 逻辑关系枚举，用于定义多个权限之间的逻辑组合方式。
 *
 * <p>在需要校验多个权限的场景下，此枚举决定了权限之间的逻辑关系：</p>
 * <ul>
 *     <li>{@link #AND} - 与逻辑：用户必须同时拥有所有列出的权限才能通过校验</li>
 *     <li>{@link #OR} - 或逻辑：用户只需拥有其中任意一个权限即可通过校验</li>
 * </ul>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 使用 AND 逻辑：用户必须同时拥有 "user:list" 和 "user:export" 权限
 * &#64;RequireFunctionPermission(permissionCode = "user:list,user:export", logic = Logical.AND)
 *
 * // 使用 OR 逻辑：用户拥有 "admin:manage" 或 "super:admin" 任一权限即可
 * &#64;RequireFunctionPermission(permissionCode = "admin:manage,super:admin", logic = Logical.OR)
 * </pre>
 *
 * <p><b>使用场景：</b></p>
 * <ul>
 *     <li>复杂权限控制：某些操作需要多个权限的组合</li>
 *     <li>灵活权限匹配：某些操作只需要多个权限中的任意一个</li>
 *     <li>与 {@link com.instancescale.common.annotation.RequireFunctionPermission} 配合使用</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.annotation.RequireFunctionPermission
 * @see com.instancescale.common.aspect.RequireFunctionPermissionAspect
 */
public enum Logical {
    /**
     * 与逻辑：必须同时拥有所有权限。
     *
     * <p>当使用 AND 逻辑时，用户必须同时拥有 permissionCode 中列出的所有权限才能通过校验。
     * 例如：permissionCode = "user:list,user:export" 且 logic = Logical.AND，
     * 则用户必须同时拥有 "user:list" 和 "user:export" 两个权限。</p>
     *
     * <p><b>校验规则：</b>所有权限都必须存在，缺少任何一个都会导致校验失败。</p>
     */
    AND,

    /**
     * 或逻辑：只需拥有其中任意一个权限。
     *
     * <p>当使用 OR 逻辑时，用户只需拥有 permissionCode 中列出的任意一个权限即可通过校验。
     * 例如：permissionCode = "admin:manage,super:admin" 且 logic = Logical.OR，
     * 则用户拥有 "admin:manage" 或 "super:admin" 任一权限即可。</p>
     *
     * <p><b>校验规则：</b>只需存在一个权限即可，全部缺失才会导致校验失败。</p>
     */
    OR
}