package com.instancescale.parametervalid.aspect;

import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.parametervalid.annotation.NotNullField;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 持久化前非空字段校验：失败阻断 insert，成功才放行。
 */
class NotNullFieldAspectTest {

    private final NotNullFieldAspect aspect = new NotNullFieldAspect();

    @Test
    void missingRequiredFieldBlocksWrite() throws Throwable {
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getArgs()).thenReturn(new Object[]{new UserPo(null)});

        assertThatThrownBy(() -> aspect.checkNotNullFieldBeforeDb(pjp))
                .isInstanceOf(InstanceScaleException.class)
                .hasMessageContaining("用户名不能为空")
                .hasMessageContaining("username");
        verify(pjp, never()).proceed();
    }

    @Test
    void completeEntityProceeds() throws Throwable {
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getArgs()).thenReturn(new Object[]{new UserPo("alice")});
        when(pjp.proceed()).thenReturn(1);

        assertThat(aspect.checkNotNullFieldBeforeDb(pjp)).isEqualTo(1);
        verify(pjp).proceed();
    }

    static class UserPo {
        @NotNullField(message = "用户名不能为空")
        private final String username;

        UserPo(String username) {
            this.username = username;
        }
    }
}
