package com.instancescale.crypto.digest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * 摘要算法工具类。
 * <p>
 * 提供 MD5、SHA-256、SHA-512 等常用摘要算法的计算功能，
 * 支持返回十六进制字符串和 Base64 编码两种格式。
 * </p>
 *
 * <p>注意：摘要算法是单向不可逆的，常用于密码校验、数据完整性验证等场景。
 * MD5 算法安全性较低，不建议用于安全敏感场景，推荐使用 SHA-256 或更高版本。</p>
 *
 * <p>使用示例:</p>
 * <pre>
 * String hash = DigestUtil.sha256("待摘要数据");
 * String base64Hash = DigestUtil.sha256Base64("待摘要数据");
 * </pre>
 *
 * @author InstanceScale
 */
public final class DigestUtil {

    /** 私有构造方法，防止工具类被实例化 */
    private DigestUtil() {
    }

    /**
     * 计算 MD5 摘要（十六进制格式）。
     *
     * @param data 待摘要的数据字符串
     * @return 32 位小写十六进制摘要字符串
     */
    public static String md5(String data) {
        return hash("MD5", data);
    }

    /**
     * 计算 SHA-256 摘要（十六进制格式）。
     *
     * @param data 待摘要的数据字符串
     * @return 64 位小写十六进制摘要字符串
     */
    public static String sha256(String data) {
        return hash("SHA-256", data);
    }

    /**
     * 计算 SHA-512 摘要（十六进制格式）。
     *
     * @param data 待摘要的数据字符串
     * @return 128 位小写十六进制摘要字符串
     */
    public static String sha512(String data) {
        return hash("SHA-512", data);
    }

    /**
     * 计算 MD5 摘要（Base64 格式）。
     *
     * @param data 待摘要的数据字符串
     * @return Base64 编码的摘要字符串
     */
    public static String md5Base64(String data) {
        return hashBase64("MD5", data);
    }

    /**
     * 计算 SHA-256 摘要（Base64 格式）。
     *
     * @param data 待摘要的数据字符串
     * @return Base64 编码的摘要字符串
     */
    public static String sha256Base64(String data) {
        return hashBase64("SHA-256", data);
    }

    /**
     * 使用指定算法计算摘要（返回十六进制格式）。
     *
     * @param algorithm 摘要算法名称（如 "MD5"、"SHA-256"、"SHA-512"）
     * @param data      待摘要的数据字符串
     * @return 小写十六进制摘要字符串
     * @throws RuntimeException 摘要计算失败时抛出
     */
    private static String hash(String algorithm, String data) {
        try {
            // 获取指定算法的 MessageDigest 实例
            MessageDigest digest = MessageDigest.getInstance(algorithm);
            // 将输入字符串转换为 UTF-8 字节数组并计算摘要
            byte[] hashBytes = digest.digest(data.getBytes(StandardCharsets.UTF_8));
            // 将摘要字节数组转换为十六进制字符串
            // 每个字节转换为两位十六进制数（不足两位前补零）
            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            // NoSuchAlgorithmException 不应发生，因为算法名是硬编码的
            throw new RuntimeException(algorithm + " digest failed", e);
        }
    }

    /**
     * 使用指定算法计算摘要（返回 Base64 格式）。
     *
     * @param algorithm 摘要算法名称（如 "MD5"、"SHA-256"）
     * @param data      待摘要的数据字符串
     * @return Base64 编码的摘要字符串
     * @throws RuntimeException 摘要计算失败时抛出
     */
    private static String hashBase64(String algorithm, String data) {
        try {
            // 获取指定算法的 MessageDigest 实例
            MessageDigest digest = MessageDigest.getInstance(algorithm);
            // 计算摘要并编码为 Base64 字符串
            // Base64 编码比十六进制更紧凑，适合二进制数据传输
            byte[] hashBytes = digest.digest(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashBytes);
        } catch (Exception e) {
            throw new RuntimeException(algorithm + " digest failed", e);
        }
    }
}
