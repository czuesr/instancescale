package com.instancescale.crypto.sign;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * RSA 数字签名工具类。
 * <p>
 * 基于 SHA256withRSA 算法提供数据签名和验签功能。
 * 数字签名用于验证数据的完整性和来源真实性，确保数据未被篡改。
 * </p>
 *
 * <p>使用示例:</p>
 * <pre>
 * KeyPair keyPair = RsaUtil.generateKeyPair();
 * String privateKey = Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());
 * String publicKey = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
 * String signature = SignUtil.sign("待签名数据", privateKey);
 * boolean valid = SignUtil.verify("待签名数据", signature, publicKey);
 * </pre>
 *
 * @author InstanceScale
 */
public final class SignUtil {

    /** 签名算法：SHA-256 摘要 + RSA 签名 */
    private static final String SHA256_WITH_RSA = "SHA256withRSA";

    /** 私有构造方法，防止工具类被实例化 */
    private SignUtil() {
    }

    /**
     * 使用私钥对数据进行签名。
     * <p>
     * 对数据进行 SHA-256 摘要计算，然后使用 RSA 私钥签名，
     * 返回 Base64 编码的签名值。
     * </p>
     *
     * @param data            待签名的数据字符串
     * @param privateKeyBase64 Base64 编码的 RSA 私钥（PKCS#8 格式）
     * @return Base64 编码的签名值
     * @throws RuntimeException 签名失败时抛出
     */
    public static String sign(String data, String privateKeyBase64) {
        try {
            // 1. 从 Base64 字符串解码并加载 RSA 私钥对象
            PrivateKey privateKey = loadPrivateKey(privateKeyBase64);
            // 2. 获取 SHA256withRSA 签名算法实例
            Signature signature = Signature.getInstance(SHA256_WITH_RSA);
            // 3. 使用私钥初始化签名器（签名模式）
            signature.initSign(privateKey);
            // 4. 将待签名数据转换为字节数组并更新到签名器
            //    使用 UTF-8 编码确保跨平台一致性
            signature.update(data.getBytes(StandardCharsets.UTF_8));
            // 5. 执行签名运算并将结果编码为 Base64 字符串
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (Exception e) {
            // 签名失败时包装为运行时异常抛出
            throw new RuntimeException("Sign failed", e);
        }
    }

    /**
     * 使用公钥验证签名。
     * <p>
     * 对数据进行 SHA-256 摘要计算，然后使用 RSA 公钥验证签名值的有效性。
     * </p>
     *
     * @param data            原始数据字符串
     * @param signatureBase64 Base64 编码的签名值
     * @param publicKeyBase64 Base64 编码的 RSA 公钥（X.509 格式）
     * @return {@code true} 表示签名有效，{@code false} 表示签名无效
     * @throws RuntimeException 验签过程失败时抛出
     */
    public static boolean verify(String data, String signatureBase64, String publicKeyBase64) {
        try {
            // 1. 从 Base64 字符串解码并加载 RSA 公钥对象
            PublicKey publicKey = loadPublicKey(publicKeyBase64);
            // 2. 获取 SHA256withRSA 签名算法实例
            Signature signature = Signature.getInstance(SHA256_WITH_RSA);
            // 3. 使用公钥初始化验签器（验证模式）
            signature.initVerify(publicKey);
            // 4. 将原始数据更新到验签器
            signature.update(data.getBytes(StandardCharsets.UTF_8));
            // 5. 解码 Base64 签名值并执行验证
            //    返回 true 表示签名有效，false 表示签名无效或数据被篡改
            return signature.verify(Base64.getDecoder().decode(signatureBase64));
        } catch (Exception e) {
            throw new RuntimeException("Verify failed", e);
        }
    }

    /**
     * 从 Base64 字符串加载 RSA 公钥。
     *
     * @param base64 Base64 编码的公钥（X.509 格式）
     * @return 公钥对象
     * @throws RuntimeException 加载失败时抛出
     */
    private static PublicKey loadPublicKey(String base64) {
        try {
            // 1. Base64 解码得到公钥的原始字节数组
            byte[] keyBytes = Base64.getDecoder().decode(base64);
            // 2. 使用 X509EncodedKeySpec 规范（标准公钥编码格式）
            //    通过 KeyFactory 生成 RSA 公钥对象
            return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(keyBytes));
        } catch (Exception e) {
            throw new RuntimeException("Load public key failed", e);
        }
    }

    /**
     * 从 Base64 字符串加载 RSA 私钥。
     *
     * @param base64 Base64 编码的私钥（PKCS#8 格式）
     * @return 私钥对象
     * @throws RuntimeException 加载失败时抛出
     */
    private static PrivateKey loadPrivateKey(String base64) {
        try {
            // 1. Base64 解码得到私钥的原始字节数组
            byte[] keyBytes = Base64.getDecoder().decode(base64);
            // 2. 使用 PKCS8EncodedKeySpec 规范（标准私钥编码格式）
            //    通过 KeyFactory 生成 RSA 私钥对象
            //    安全注意：私钥应妥善保管，不应硬编码在源码中
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
        } catch (Exception e) {
            throw new RuntimeException("Load private key failed", e);
        }
    }
}
