package com.instancescale.template.crypto;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SensitiveFieldCodecTest {

    private final SensitiveFieldCodec codec =
            new SensitiveFieldCodec("gpH04CwivnR23vl817R3ZNnVerkgGk/SS2LLx86N4dY=");

    @Test
    void hashUsesDecodedKeyBytesAndDiffersFromLegacy() {
        String hash = codec.hash("13800000001");
        String legacy = codec.legacyHash("13800000001");
        assertThat(hash).hasSize(64).isNotEqualTo(legacy);
        assertThat(codec.hash("13800000001")).isEqualTo(hash);
    }

    @Test
    void encryptRoundTrip() {
        String cipher = codec.encrypt("13800000001");
        assertThat(cipher).isNotEqualTo("13800000001");
        assertThat(codec.decrypt(cipher)).isEqualTo("13800000001");
    }

    @Test
    void prodRejectsDemoFieldKey() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        assertThatThrownBy(() -> new SensitiveFieldCodec(SensitiveFieldCodec.DEMO_LOCAL_KEY, env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TEMPLATE_FIELD_KEY");
    }
}
