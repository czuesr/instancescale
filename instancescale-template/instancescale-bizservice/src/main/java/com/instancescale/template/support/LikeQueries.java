package com.instancescale.template.support;

/**
 * SQL LIKE 查询辅助。
 * <p>转义 {@code %}、{@code _} 与反斜杠，避免用户输入被当成通配符。</p>
 */
public final class LikeQueries {

    private LikeQueries() {
    }

    /**
     * 转义 LIKE 特殊字符，配合 {@code ESCAPE '\'} 使用。
     *
     * @param raw 原始关键字
     * @return 转义后的关键字；raw 为 null 时返回 null
     */
    public static String escape(String raw) {
        if (raw == null) {
            return null;
        }
        return raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
