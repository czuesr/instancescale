package com.instancescale.parametervalid.aspect;

import com.instancescale.model.exception.InstanceScaleException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 参数校验失败必须抛出可读消息，且不得继续执行业务方法。
 */
class ParameterValidationAspectTest {

    private ParameterValidationAspect aspect;

    @BeforeEach
    void setUp() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        aspect = new ParameterValidationAspect(validator);
    }

    @Test
    void validArgumentProceeds() throws Throwable {
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getArgs()).thenReturn(new Object[]{new CreateUser("alice")});
        when(pjp.proceed()).thenReturn("created");

        assertThat(aspect.around(pjp)).isEqualTo("created");
        verify(pjp).proceed();
    }

    @Test
    void blankFieldReturnsInterpolatedMessage() throws Throwable {
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getArgs()).thenReturn(new Object[]{new CreateUser(" ")});

        assertThatThrownBy(() -> aspect.around(pjp))
                .isInstanceOf(InstanceScaleException.class)
                .hasMessageNotContaining("{")
                .extracting(ex -> ((InstanceScaleException) ex).getErrorCode())
                .isEqualTo("INVALID_PARAMETER");
        verify(pjp, never()).proceed();
    }

    @Test
    void nullArgumentRejectedBeforeProceed() throws Throwable {
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getArgs()).thenReturn(new Object[]{null});

        assertThatThrownBy(() -> aspect.around(pjp))
                .isInstanceOf(InstanceScaleException.class)
                .hasMessageContaining("null");
        verify(pjp, never()).proceed();
    }

    static class CreateUser {
        @NotBlank(message = "用户名不能为空")
        private final String name;

        CreateUser(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }
    }
}
