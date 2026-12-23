package com.instancescale.crypto.rsa;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import javax.crypto.Cipher;

/**
 * RSA 非对称加密工具类。
 * <p>
 * 基于 RSA/ECB/OAEPWithSHA-256AndMGF1Padding 模式提供数据的加密和解密功能。
 * OAEP 填充模式比传统的 PKCS1v1.5 更安全，能有效防止选择密文攻击。
 * </p>
 *
 * <p>使用示例:</p>
 * <pre>
 * KeyPair keyPair = RsaUtil.generateKeyPair();
 * String publicKey = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
 * String privateKey = Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());
 * String encrypted = RsaUtil.encrypt("敏感数据", publicKey);
 * String decrypted = RsaUtil.decrypt(encrypted, privateKey);
 * </pre>
 *
 * @author InstanceScale
 */
public final class RsaUtil {

    /** 加密算法名称 */
    private static final String RSA = "RSA";

    /** RSA 加密模式：ECB + OAEP 填充（SHA-256 + MGF1） */
    private static final String RSA_ECB_OAEP = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";

    /** 私有构造方法，防止工具类被实例化 */
    private RsaUtil() {
    }

    /**
     * 生成 RSA 密钥对。
     * <p>生成 2048 位的 RSA 密钥对，包含公钥和私钥。</p>
     *
     * @return RSA 密钥对（{@link KeyPair}）
     * @throws RuntimeException 密钥生成失败时抛出
     */
    public static KeyPair generateKeyPair() {
        try {
            // 获取 RSA 密钥对生成器实例
            KeyPairGenerator generator = KeyPairGenerator.getInstance(RSA);
            // 初始化密钥长度为 2048 位（当前安全推荐长度）
            // 1024 位已被认为不够安全，4096 位性能开销较大
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new RuntimeException("RSA key pair generation failed", e);
        }
    }

    /**
     * RSA 公钥加密。
     * <p>使用 Base64 编码的公钥对明文进行加密，返回 Base64 编码的密文。</p>
     *
     * @param plaintext       明文字符串
     * @param publicKeyBase64 Base64 编码的公钥
     * @return Base64 编码的密文
     * @throws RuntimeException 加密失败时抛出
     */
    public static String encrypt(String plaintext, String publicKeyBase64) {
        try {
            // 1. 从 Base64 字符串加载 RSA 公钥
            PublicKey publicKey = loadPublicKey(publicKeyBase64);
            // 2. 获取 OAEP 填充模式的 Cipher 实例
            //    OAEP 比 PKCS1v1.5 更安全，提供随机填充防止选择密文攻击
            Cipher cipher = Cipher.getInstance(RSA_ECB_OAEP);
            // 3. 初始化 Cipher 为加密模式，使用公钥
            cipher.init(Cipher.ENCRYPT_MODE, publicKey);
            // 4. 将明文转换为 UTF-8 字节数组后执行加密
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            // 5. 将加密后的字节数组编码为 Base64 字符串以便传输和存储
            return Base64.getEncoder().encodeToString(encrypted);
        } catch (Exception e) {
            throw new RuntimeException("RSA encryption failed", e);
        }
    }

    /**
     * RSA 私钥解密。
     * <p>使用 Base64 编码的私钥对密文进行解密，返回原始明文。</p>
     *
     * @param ciphertext      Base64 编码的密文
     * @param privateKeyBase64 Base64 编码的私钥
     * @return 解密后的明文字符串
     * @throws RuntimeException 解密失败时抛出
     */
    public static String decrypt(String ciphertext, String privateKeyBase64) {
        try {
            // 1. 从 Base64 字符串加载 RSA 私钥
            PrivateKey privateKey = loadPrivateKey(privateKeyBase64);
            // 2. 获取 OAEP 填充模式的 Cipher 实例（需与加密时一致）
            Cipher cipher = Cipher.getInstance(RSA_ECB_OAEP);
            // 3. 初始化 Cipher 为解密模式，使用私钥
            cipher.init(Cipher.DECRYPT_MODE, privateKey);
            // 4. 解码 Base64 密文，执行解密运算
            byte[] decrypted = cipher.doFinal(Base64.getDecoder().decode(ciphertext));
            // 5. 将解密后的字节数组按 UTF-8 编码转换为明文字符串
            return new String(decrypted, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("RSA decryption failed", e);
        }
    }

    /**
     * 从 Base64 字符串加载 RSA 公钥。
     *
     * @param base64 Base64 编码的公钥（X.509 格式）
     * @return 公钥对象
     * @throws RuntimeException 加载失败时抛出
     */
    public static PublicKey loadPublicKey(String base64) {
        try {
            // Base64 解码得到公钥的原始字节数组
            byte[] keyBytes = Base64.getDecoder().decode(base64);
            // X509EncodedKeySpec 是公钥的标准编码规范（ASN.1/DER 格式）
            X509EncodedKeySpec spec = new X509EncodedKeySpec(keyBytes);
            // 通过 KeyFactory 将字节规范转换为 RSA 公钥对象
            return KeyFactory.getInstance(RSA).generatePublic(spec);
        } catch (Exception e) {
            throw new RuntimeException("Load RSA public key failed", e);
        }
    }

    /**
     * 从 Base64 字符串加载 RSA 私钥。
     *
     * @param base64 Base64 编码的私钥（PKCS#8 格式）
     * @return 私钥对象
     * @throws RuntimeException 加载失败时抛出
     */
    public static PrivateKey loadPrivateKey(String base64) {
        try {
            // Base64 解码得到私钥的原始字节数组
            byte[] keyBytes = Base64.getDecoder().decode(base64);
            // PKCS8EncodedKeySpec 是私钥的标准编码规范（比 PKCS#1 更通用）
            PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(keyBytes);
            // 通过 KeyFactory 将字节规范转换为 RSA 私钥对象
            return KeyFactory.getInstance(RSA).generatePrivate(spec);
        } catch (Exception e) {
            throw new RuntimeException("Load RSA private key failed", e);
        }
    }
}
