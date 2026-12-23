package com.instancescale.template.feign.fallback;

import com.instancescale.feign.fallback.AbstractFallbackFactory;
import com.instancescale.model.api.response.ApiResult;
import com.instancescale.template.constants.AppConstants;
import com.instancescale.template.dto.res.user.UserFeignResDTO;
import com.instancescale.template.feign.UserFeignClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 用户 Feign 熔断降级工厂。
 * <p>
 * 当目标服务不可用时，自动触发降级逻辑，返回友好的错误提示。
 * </p>
 */
@Component
@Slf4j
public class UserFeignClientFallbackFactory extends AbstractFallbackFactory<UserFeignClient> {

    @Override
    protected String getServiceName() {
        return AppConstants.APP_NAME;
    }

    @Override
    protected UserFeignClient createFallbackInstance(Throwable cause) {
        return new UserFeignClient() {
            @Override
            public ApiResult<UserFeignResDTO> get() {
                log.warn("用户服务熔断降级");
                return ApiResult.error("FALLBACK", "服务暂时不可用，请稍后重试");
            }
        };
    }
}
