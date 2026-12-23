package com.instancescale.crypto.digest;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 摘要结果必须稳定且长度符合算法定义，避免热路径哈希漂移。
 */
class DigestUtilTest {

    @Test
    void sha256IsDeterministicAndHexLength() {
        String first = DigestUtil.sha256("instancescale");
        String second = DigestUtil.sha256("instancescale");
        assertThat(first).isEqualTo(second).hasSize(64).matches("[0-9a-f]+");
        assertThat(DigestUtil.sha256("instancescale!")).isNotEqualTo(first);
    }

    @Test
    void sha512HasExpectedLength() {
        assertThat(DigestUtil.sha512("instancescale")).hasSize(128);
    }
}
