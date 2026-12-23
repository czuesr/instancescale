package com.instancescale.feign.fallback;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.errorcode.BaseErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 空值兜底必须返回类型安全默认值，ApiResult 带 RPC_EXCEPTION，避免调用方 NPE。
 */
class TypedNullFallbackFactoryTest {

    @Test
    void apiResultFallbackUsesRpcException() {
        OrderClient client = fallback();
        ApiResult<String> result = client.find("1");
        assertThat(result.getCode()).isEqualTo(BaseErrorCode.RPC_EXCEPTION.getErrorCode());
        assertThat(result.getData()).isNull();
    }

    @Test
    void primitiveAndOptionalDefaults() {
        OrderClient client = fallback();
        assertThat(client.count()).isZero();
        assertThat(client.available()).isFalse();
        assertThat(client.maybe()).isEmpty();
        assertThat(client.name()).isNull();
    }

    private static OrderClient fallback() {
        Object proxy = new TypedNullFallbackFactory(OrderClient.class, "order-service")
                .create(new IllegalStateException("timeout"));
        return (OrderClient) proxy;
    }

    interface OrderClient {
        ApiResult<String> find(String id);

        int count();

        boolean available();

        Optional<String> maybe();

        String name();
    }
}
