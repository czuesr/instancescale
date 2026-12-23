package com.instancescale.crypto.aes;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AES-GCM 往返、密钥解析与篡改检测。
 * {@link AesUtil#generateKey()} 返回 Base64(32 bytes)，必须能直接用于加解密。
 */
class AesUtilTest {

    @Test
    void generateKeyRoundTripSucceeds() {
        String key = AesUtil.generateKey();
        String cipher = AesUtil.encrypt("敏感数据-InstanceScale", key);
        assertThat(cipher).isNotBlank().isNotEqualTo("敏感数据-InstanceScale");
        assertThat(AesUtil.decrypt(cipher, key)).isEqualTo("敏感数据-InstanceScale");
    }

    @Test
    void samePlaintextProducesDifferentCiphertext() {
        String key = AesUtil.generateKey();
        String first = AesUtil.encrypt("same", key);
        String second = AesUtil.encrypt("same", key);
        assertThat(first).isNotEqualTo(second);
        assertThat(AesUtil.decrypt(first, key)).isEqualTo("same");
        assertThat(AesUtil.decrypt(second, key)).isEqualTo("same");
    }

    @Test
    void utf8KeyOf32BytesWorks() {
        String key = "0123456789abcdef0123456789abcdef";
        assertThat(key.getBytes(StandardCharsets.UTF_8)).hasSize(32);
        String cipher = AesUtil.encrypt("plain", key);
        assertThat(AesUtil.decrypt(cipher, key)).isEqualTo("plain");
    }

    @Test
    void paddedBase64Aes128KeyIsNotTreatedAsUtf8() {
        byte[] raw = "0123456789abcdef".getBytes(StandardCharsets.UTF_8);
        String base64 = Base64.getEncoder().encodeToString(raw);
        assertThat(base64).hasSize(24).contains("=");
        String cipher = AesUtil.encrypt("payload", base64);
        assertThat(AesUtil.decrypt(cipher, base64)).isEqualTo("payload");
        assertThat(AesUtil.toSecretKey(base64).getEncoded()).isEqualTo(raw);
    }

    @Test
    void tamperedCiphertextFailsAuthentication() {
        String key = AesUtil.generateKey();
        String cipher = AesUtil.encrypt("intact", key);
        byte[] decoded = Base64.getDecoder().decode(cipher);
        decoded[decoded.length - 1] ^= 0x01;
        String tampered = Base64.getEncoder().encodeToString(decoded);
        assertThatThrownBy(() -> AesUtil.decrypt(tampered, key))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("decryption failed");
    }

    @Test
    void wrongKeyFailsDecrypt() {
        String cipher = AesUtil.encrypt("secret", AesUtil.generateKey());
        assertThatThrownBy(() -> AesUtil.decrypt(cipher, AesUtil.generateKey()))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void blankOrIllegalKeyRejected() {
        assertThatThrownBy(() -> AesUtil.encrypt("x", " "))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> AesUtil.toSecretKey("short"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AesUtil.toSecretKey(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
