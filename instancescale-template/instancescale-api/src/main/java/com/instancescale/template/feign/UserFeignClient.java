package com.instancescale.template.feign;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.template.constants.AppConstants;
import com.instancescale.template.dto.res.user.UserFeignResDTO;
import com.instancescale.template.feign.fallback.UserFeignClientFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 用户服务 Feign 客户端。
 * <p>只声明跨服务查询契约；熔断降级由 FallbackFactory 承担。</p>
 */
@FeignClient(name = AppConstants.APP_NAME,
        contextId = "UserFeignClient",
        url = "${instancescale.template.self-url:http://127.0.0.1:${server.port:8080}}",
        path = "/feign/user",
        fallbackFactory = UserFeignClientFallbackFactory.class)
public interface UserFeignClient {

    @GetMapping("/get")
    ApiResult<UserFeignResDTO> get();
}
