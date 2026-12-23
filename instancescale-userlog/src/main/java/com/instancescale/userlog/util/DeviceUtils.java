package com.instancescale.userlog.util;

import jakarta.servlet.http.HttpServletRequest;

import lombok.Builder;
import lombok.Data;

/**
 * 设备信息解析工具类
 * ============================================================
 * 通过解析 HTTP 请求中的 User-Agent 字符串，提取设备类型、操作系统和浏览器信息。
 * 用于 UserLogAspect 填充 UserActionLog 中的 os、browser、deviceType 字段。
 *
 * 解析策略（字符串匹配，非正则）：
 * - 设备类型：通过 "mobile"/"android"/"iphone"/"ipad"/"tablet" 关键词判断
 * - 操作系统：按 Windows/macOS/Android/iOS/Linux 优先级匹配
 * - 浏览器：按 Edge/Chrome/Firefox/Safari/Opera/IE 优先级匹配
 *   （注意：Chrome 会同时包含 "Chrome/" 和 "Safari/"，需排除 Safari）
 *
 * 局限性：
 * - UA 字符串可能被客户端伪造
 * - 无法识别所有浏览器和设备型号
 * - 仅提取粗粒度信息（如 "Chrome" 而非具体版本号）
 */
public class DeviceUtils {

    /** 私有构造函数，防止工具类被实例化 */
    private DeviceUtils() {
    }

    /**
     * 解析 User-Agent 字符串，提取设备信息
     *
     * @param userAgent HTTP 请求的 User-Agent 头值
     * @return 设备信息对象（包含 deviceType、os、browser）
     */
    public static DeviceInfo parseUserAgent(String userAgent) {
        if (userAgent == null || userAgent.isEmpty()) {
            return DeviceInfo.builder().deviceType("Unknown").os("Unknown").browser("Unknown").build();
        }
        String deviceType = parseDeviceType(userAgent);
        String os = parseOS(userAgent);
        String browser = parseBrowser(userAgent);
        return DeviceInfo.builder().deviceType(deviceType).os(os).browser(browser).build();
    }

    /**
     * 解析设备类型
     * Mobile: 包含 mobile/android/iphone 关键词
     * Tablet: 包含 ipad/tablet 关键词
     * PC:     默认（不包含移动端特征）
     */
    private static String parseDeviceType(String userAgent) {
        String ua = userAgent.toLowerCase();
        if (ua.contains("mobile") || ua.contains("android") || ua.contains("iphone")) {
            return "Mobile";
        }
        if (ua.contains("ipad") || ua.contains("tablet")) {
            return "Tablet";
        }
        return "PC";
    }

    /**
     * 解析操作系统
     * 按 Windows 各版本 -> macOS -> Android -> iOS -> Linux 的优先级匹配
     * Android 版本号从 UA 中截取（如 "Android 12"）
     */
    private static String parseOS(String userAgent) {
        String ua = userAgent.toLowerCase();
        if (ua.contains("windows nt 10")) return "Windows 10";
        if (ua.contains("windows nt 6.3")) return "Windows 8.1";
        if (ua.contains("windows nt 6.2")) return "Windows 8";
        if (ua.contains("windows nt 6.1")) return "Windows 7";
        if (ua.contains("windows")) return "Windows";
        if (ua.contains("mac os x")) return "macOS";
        if (ua.contains("android")) {
            int start = ua.indexOf("android");
            int end = ua.indexOf(";", start);
            if (end > start) {
                return ua.substring(start, end).replace("android ", "Android ");
            }
            return "Android";
        }
        if (ua.contains("iphone os") || ua.contains("ipad")) return "iOS";
        if (ua.contains("linux")) return "Linux";
        return "Unknown";
    }

    /**
     * 解析浏览器
     * 按优先级匹配：Edge > Chrome > Firefox > Safari > Opera > IE
     * 注意：Edge 同时包含 "Chrome/" 和 "Safari/"，需优先检测
     * Chrome 同时包含 "Chrome/" 和 "Safari/"，通过排除 Chromium 区分
     */
    private static String parseBrowser(String userAgent) {
        String ua = userAgent.toLowerCase();
        if (ua.contains("edg/")) return "Edge";
        if (ua.contains("chrome/") && !ua.contains("chromium/")) return "Chrome";
        if (ua.contains("firefox/")) return "Firefox";
        if (ua.contains("safari/") && !ua.contains("chrome/")) return "Safari";
        if (ua.contains("opera/") || ua.contains("opr/")) return "Opera";
        if (ua.contains("msie") || ua.contains("trident/")) return "IE";
        return "Unknown";
    }

    /**
     * 设备信息数据对象
     * 包含从 User-Agent 解析出的三项核心信息。
     */
    @Data
    @Builder
    public static class DeviceInfo {
        /** 设备类型（Mobile/Tablet/PC/Unknown） */
        private String deviceType;

        /** 操作系统（Windows 10/macOS/Android/iOS/Linux/Unknown） */
        private String os;

        /** 浏览器名称（Chrome/Firefox/Safari/Edge/Opera/IE/Unknown） */
        private String browser;
    }
}