package com.instancescale.generatecode.util;

/**
 * 命名转换工具类。
 * <p>
 * 提供数据库命名（下划线风格）与 Java 命名（驼峰风格）之间的相互转换，
 * 用于代码生成时将表名、列名转换为符合 Java 命名规范的类名、变量名和字段名。
 * </p>
 *
 * @author InstanceScale
 */
public final class NameConverter {

    /** 私有构造函数，防止工具类被实例化 */
    private NameConverter() {}

    /**
     * 将数据库表名转换为 Java 类名（大驼峰风格）。
     * <p>
     * 转换逻辑：
     * 1. 如果指定了表前缀且表名以该前缀开头，则先去除前缀
     * 2. 将剩余部分从下划线风格转换为大驼峰风格（首字母大写）
     * </p>
     *
     * @param tableName 数据库表名，例如 "sys_user_info"
     * @param prefix    表前缀，例如 "sys_"，去除后剩余部分参与转换；可为 null 或空
     * @return Java 类名，例如 "UserInfo"；表名为 null 或空时返回 "Unknown"
     */
    public static String toClassName(String tableName, String prefix) {
        if (tableName == null || tableName.isEmpty()) {
            return "Unknown";
        }
        String name = tableName;
        // 去除表前缀（如果存在）
        if (prefix != null && !prefix.isEmpty() && name.startsWith(prefix)) {
            name = name.substring(prefix.length());
        }
        // 转换为大驼峰风格
        return underscoreToCamel(name, true);
    }

    /**
     * 将数据库表名转换为 Java 变量名（小驼峰风格）。
     * <p>
     * 先调用 {@link #toClassName} 获取大驼峰类名，再将首字母转为小写。
     * 例如 "sys_user_info" -> "userInfo"
     * </p>
     *
     * @param tableName 数据库表名
     * @param prefix    表前缀，可为 null 或空
     * @return Java 变量名，首字母小写
     */
    public static String toVariableName(String tableName, String prefix) {
        String className = toClassName(tableName, prefix);
        return Character.toLowerCase(className.charAt(0)) + className.substring(1);
    }

    /**
     * 将数据库列名转换为 Java 字段名（小驼峰风格）。
     * <p>
     * 例如 "user_name" -> "userName"，首字母小写。
     * </p>
     *
     * @param columnName 数据库列名，例如 "created_at"
     * @return Java 字段名，例如 "createdAt"
     */
    public static String toFieldName(String columnName) {
        return underscoreToCamel(columnName, false);
    }

    /**
     * 将下划线风格字符串转换为驼峰风格字符串。
     * <p>
     * 遇到下划线时，将下一个字符大写（或小写，取决于 {@code capitalizeFirst} 参数）。
     * 例如：
     * <ul>
     *   <li>"user_name" + capitalizeFirst=false -> "userName"</li>
     *   <li>"user_name" + capitalizeFirst=true -> "UserName"</li>
     * </ul>
     * </p>
     *
     * @param str              待转换的下划线风格字符串
     * @param capitalizeFirst  是否将第一个字符大写（true=大驼峰，false=小驼峰）
     * @return 转换后的驼峰风格字符串；输入为 null 或空时原样返回
     */
    public static String underscoreToCamel(String str, boolean capitalizeFirst) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        StringBuilder result = new StringBuilder();
        // 初始状态：如果 capitalizeFirst 为 true，则第一个字符大写
        boolean nextUpper = capitalizeFirst;
        for (int i = 0; i < str.length(); i++) {
            char c = str.charAt(i);
            if (c == '_') {
                // 遇到下划线，标记下一个字符需要大写
                nextUpper = true;
            } else if (nextUpper) {
                // 下划线后的第一个字符大写
                result.append(Character.toUpperCase(c));
                nextUpper = false;
            } else {
                // 其余字符统一小写
                result.append(Character.toLowerCase(c));
            }
        }
        return result.toString();
    }

    /**
     * 将驼峰风格字符串转换为下划线风格字符串。
     * <p>
     * 在每个大写字母前插入下划线，并将该字母转为小写。
     * 例如 "userName" -> "user_name"，"UserName" -> "user_name"
     * </p>
     *
     * @param str 待转换的驼峰风格字符串
     * @return 下划线风格字符串（全小写）；输入为 null 或空时原样返回
     */
    public static String camelToUnderscore(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < str.length(); i++) {
            char c = str.charAt(i);
            if (Character.isUpperCase(c)) {
                // 大写字母前插入下划线（非首字母时）
                if (i > 0) {
                    result.append('_');
                }
                result.append(Character.toLowerCase(c));
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }
}
