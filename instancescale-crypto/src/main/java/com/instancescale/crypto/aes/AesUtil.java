package com.instancescale.crypto.aes;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES 对称加密工具类。
 * <p>
 * 基于 AES/GCM/NoPadding 模式提供数据的加密和解密功能。
 * GCM 模式同时提供数据的机密性和完整性保护（认证加密）。
 * </p>
 *
 * <p>密文格式: {@code Base64(IV + ciphertext + tag)}，其中 IV 为 12 字节随机数。</p>
 *
 * <p>使用示例:</p>
 * <pre>
 * String key = AesUtil.generateKey();
 * String encrypted = AesUtil.encrypt("敏感数据", key);
 * String decrypted = AesUtil.decrypt(encrypted, key);
 * </pre>
 *
 * @author InstanceScale
 */
public final class AesUtil {

    /** 加密算法名称 */
    private static final String AES = "AES";

    /** AES-GCM 算法模式（无填充，GCM 自带认证标签） */
    private static final String AES_GCM = "AES/GCM/NoPadding";

    /** GCM 初始化向量（IV）长度：12 字节 */
    private static final int GCM_IV_LENGTH = 12;

    /** GCM 认证标签长度：128 位 */
    private static final int GCM_TAG_LENGTH = 128;

    /** 私有构造方法，防止工具类被实例化 */
    private AesUtil() {
    }

    /**
     * AES-GCM 加密。
     * <p>
     * 生成随机 IV，使用指定密钥对明文进行加密，
     * 返回 Base64 编码的密文（IV 拼接在密文前面）。
     * </p>
     *
     * @param plaintext 明文字符串
     * @param key       密钥字符串（需与 {@link #generateKey()} 生成的密钥格式一致）
     * @return Base64 编码的密文
     * @throws RuntimeException 加密失败时抛出
     */
    public static String encrypt(String plaintext, String key) {
        try {
            // 1. 生成 12 字节的随机初始化向量（IV）
            //    IV 必须每次加密时随机生成，确保相同明文产生不同密文
            byte[] iv = new byte[GCM_IV_LENGTH];
            new SecureRandom().nextBytes(iv);

            // 2. 解析密钥：优先接受 generateKey() 的 Base64，兼容 16/24/32 字节 UTF-8 明文密钥
            SecretKeySpec keySpec = toSecretKey(key);
            // 3. 获取 AES-GCM Cipher 实例
            //    GCM 模式同时提供加密和认证（防篡改），比 CBC 模式更安全
            Cipher cipher = Cipher.getInstance(AES_GCM);
            // 4. 初始化 Cipher 为加密模式，设置 GCM 参数（认证标签长度 128 位）
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_LENGTH, iv));
            // 5. 执行加密运算（GCM 模式自动计算认证标签）
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            // 6. 将 IV 和密文拼接：IV + 密文（含认证标签）
            //    解密时需要从密文中分离出 IV
            ByteBuffer byteBuffer = ByteBuffer.allocate(iv.length + encrypted.length);
            byteBuffer.put(iv);
            byteBuffer.put(encrypted);
            // 7. Base64 编码整个字节数组以便安全传输
            return Base64.getEncoder().encodeToString(byteBuffer.array());
        } catch (Exception e) {
            throw new RuntimeException("AES-GCM encryption failed", e);
        }
    }

    /**
     * AES-GCM 解密。
     * <p>
     * 对 Base64 编码的密文进行解码，分离出 IV 和加密数据，
     * 使用指定密钥进行解密并返回原始明文。
     * </p>
     *
     * @param ciphertext Base64 编码的密文
     * @param key        密钥字符串
     * @return 解密后的明文字符串
     * @throws RuntimeException 解密失败时抛出（包括认证失败）
     */
    public static String decrypt(String ciphertext, String key) {
        try {
            // 1. Base64 解码密文字符串
            byte[] decoded = Base64.getDecoder().decode(ciphertext);
            ByteBuffer byteBuffer = ByteBuffer.wrap(decoded);

            // 2. 从密文前 12 字节提取 IV
            byte[] iv = new byte[GCM_IV_LENGTH];
            byteBuffer.get(iv);

            // 3. 提取剩余部分作为实际加密数据（含认证标签）
            byte[] encrypted = new byte[byteBuffer.remaining()];
            byteBuffer.get(encrypted);

            // 4. 解析密钥（与加密路径一致）
            SecretKeySpec keySpec = toSecretKey(key);
            // 5. 获取 AES-GCM Cipher 实例
            Cipher cipher = Cipher.getInstance(AES_GCM);
            // 6. 初始化 Cipher 为解密模式，使用相同的 GCM 参数
            cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_LENGTH, iv));
            // 7. 执行解密运算
            //    GCM 模式会自动验证认证标签，篡改会导致 AEADBadTagException
            byte[] decrypted = cipher.doFinal(encrypted);
            // 8. 将解密后的字节数组按 UTF-8 编码转换为明文
            return new String(decrypted, StandardCharsets.UTF_8);
        } catch (Exception e) {
            // 解密失败可能原因：密钥错误、密文被篡改、IV 不匹配
            throw new RuntimeException("AES-GCM decryption failed", e);
        }
    }

    /**
     * 生成 AES-256 密钥。
     * <p>
     * 使用 KeyGenerator 生成 256 位的 AES 密钥，
     * 返回 Base64 编码的密钥字符串。
     * </p>
     *
     * @return Base64 编码的 AES 密钥
     * @throws RuntimeException 密钥生成失败时抛出
     */
    public static String generateKey() {
        try {
            // 1. 获取 AES 密钥生成器实例
            KeyGenerator keyGen = KeyGenerator.getInstance(AES);
            // 2. 初始化密钥长度为 256 位（AES 最高安全级别）
            //    需要 JCE 策略文件支持无限强度加密
            keyGen.init(256);
            // 3. 生成随机密钥
            SecretKey secretKey = keyGen.generateKey();
            // 4. 将密钥编码为 Base64 字符串以便安全存储和传输
            return Base64.getEncoder().encodeToString(secretKey.getEncoded());
        } catch (Exception e) {
            throw new RuntimeException("AES key generation failed", e);
        }
    }

    /**
     * 将密钥字符串解析为 AES {@link SecretKeySpec}。
     * <p>
     * {@link #generateKey()} 返回 Base64(32 bytes)。若直接按 UTF-8 取字节，长度为 44，
     * 不是合法 AES 密钥长度，会导致加解密失败。
     * </p>
     * <p>
     * 解析顺序：
     * <ol>
     *   <li>带 {@code =} 填充且 Base64 解码后为 16/24/32 字节：按 {@link #generateKey()} 的密钥处理
     *       （128 位 Base64 长度为 24，与 AES-192 明文密钥长度重合）</li>
     *   <li>UTF-8 字节长度为 16/24/32 时直接使用（兼容手工配置的明文密钥）</li>
     *   <li>否则按 Base64 解码，解码后长度必须为 16/24/32</li>
     * </ol>
     * </p>
     *
     * @param key 密钥字符串，不能为空
     * @return AES 密钥规格
     * @throws IllegalArgumentException 密钥为空或长度非法时抛出
     */
    static SecretKeySpec toSecretKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("AES key must not be blank");
        }
        byte[] utf8 = key.getBytes(StandardCharsets.UTF_8);
        byte[] decoded = decodeBase64Key(key);
        boolean utf8Aes = isAesKeyLength(utf8.length);
        boolean decodedAes = decoded != null && isAesKeyLength(decoded.length);
        // generateKey() 的 128/256 位 Base64 都带 '='；有填充时优先按密钥字节解释
        if (decodedAes && (key.indexOf('=') >= 0 || !utf8Aes)) {
            return new SecretKeySpec(decoded, AES);
        }
        if (utf8Aes) {
            return new SecretKeySpec(utf8, AES);
        }
        throw new IllegalArgumentException(
                "AES key must be 16/24/32 UTF-8 bytes or Base64 of those lengths");
    }

    /**
     * 尝试把密钥字符串按 Base64 解码。
     *
     * @param key 候选密钥
     * @return 解码字节；不是合法 Base64 时返回 {@code null}
     */
    private static byte[] decodeBase64Key(String key) {
        try {
            return Base64.getDecoder().decode(key);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static boolean isAesKeyLength(int length) {
        return length == 16 || length == 24 || length == 32;
    }
}
