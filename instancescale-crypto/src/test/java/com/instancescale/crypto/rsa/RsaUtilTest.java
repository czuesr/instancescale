package com.instancescale.crypto.rsa;

import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * RSA-OAEP 加解密往返；错钥必须失败，避免静默返回乱码。
 */
class RsaUtilTest {

    @Test
    void encryptDecryptRoundTrip() {
        KeyPair pair = RsaUtil.generateKeyPair();
        String publicKey = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        String privateKey = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
        String cipher = RsaUtil.encrypt("rsa-payload", publicKey);
        assertThat(RsaUtil.decrypt(cipher, privateKey)).isEqualTo("rsa-payload");
    }

    @Test
    void wrongPrivateKeyFails() {
        KeyPair pair = RsaUtil.generateKeyPair();
        KeyPair other = RsaUtil.generateKeyPair();
        String publicKey = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        String wrongPrivate = Base64.getEncoder().encodeToString(other.getPrivate().getEncoded());
        String cipher = RsaUtil.encrypt("rsa-payload", publicKey);
        assertThatThrownBy(() -> RsaUtil.decrypt(cipher, wrongPrivate))
                .isInstanceOf(RuntimeException.class);
    }
}
