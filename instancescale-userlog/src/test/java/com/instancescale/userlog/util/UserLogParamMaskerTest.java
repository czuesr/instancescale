package com.instancescale.userlog.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserLogParamMaskerTest {

    @Test
    void masksPasswordFields() {
        String masked = UserLogParamMasker.mask("[{\"oldPassword\":\"Demo@123456\",\"newPassword\":\"Next@123456\"}]");
        assertThat(masked).contains("\"oldPassword\":\"***\"").contains("\"newPassword\":\"***\"");
        assertThat(masked).doesNotContain("Demo@123456");
    }
}
