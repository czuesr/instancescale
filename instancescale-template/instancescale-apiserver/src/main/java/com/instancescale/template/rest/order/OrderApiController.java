package com.instancescale.template.rest.order;

import com.instancescale.common.annotation.RequireUserLogin;
import com.instancescale.ratelimit.annotation.RateLimit;
import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.api.response.PageResponse;
import com.instancescale.model.api.response.VoidResDto;
import com.instancescale.template.api.order.OrderApi;
import com.instancescale.template.dto.req.order.OrderCreateDTO;
import com.instancescale.template.dto.res.order.OrderResDTO;
import com.instancescale.parametervalid.annotation.ParameterValidation;
import com.instancescale.template.service.api.order.OrderApiService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 订单管理 REST 控制器
 * <p>
 * 实现 OrderApi 接口，提供订单相关的 REST API。
 * 演示框架特性：统一响应包装、参数校验、Knife4j API 文档
 * </p>
 *
 * @author instancescale-template
 */
@Tag(name = "订单管理", description = "订单创建、查询、列表等接口")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/order")
@RequiredArgsConstructor
public class OrderApiController implements OrderApi {

    private final OrderApiService orderApiService;

    /**
     * 创建订单
     * <p>
     * 演示：
     * 1. @PreventDuplication 在 Service 层实现防重复提交
     * 2. LocalMessageTemplate 保证消息最终一致性
     * </p>
     *
     * @param req 订单创建请求参数
     * @return 订单ID
     */
    @Override
    @Operation(summary = "创建订单", description = "创建新订单，支持防重复提交和可靠消息")
    @PostMapping("/create")
    @RequireUserLogin
    @RateLimit(key = "'order-create:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 20, windowSeconds = 60, message = "下单过于频繁，请稍后再试")
    @ParameterValidation
    public ApiResult<Long> create(@RequestBody OrderCreateDTO req) {
        Long orderId = orderApiService.create(req);
        return ApiResult.success(orderId);
    }

    /**
     * 查询订单详情
     *
     * @param id 订单ID
     * @return 订单详情
     */
    @Override
    @Operation(summary = "查询订单详情", description = "根据订单ID查询订单完整信息")
    @GetMapping("/get")
    @RequireUserLogin
    @RateLimit(key = "'order-get:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 60, windowSeconds = 60, message = "查询过于频繁，请稍后再试")
    public ApiResult<OrderResDTO> get(@Parameter(description = "订单ID") @RequestParam Long id) {
        OrderResDTO order = orderApiService.get(id);
        return ApiResult.success(order);
    }

    /**
     * 查询订单列表（分页）
     *
     * @param currentPage 当前页码
     * @param pageSize    每页大小
     * @param status      订单状态（可选）
     * @return 分页订单列表
     */
    @Override
    @Operation(summary = "查询订单列表", description = "分页查询订单列表")
    @GetMapping("/list")
    @RequireUserLogin
    @RateLimit(key = "'order-list:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 60, windowSeconds = 60, message = "查询过于频繁，请稍后再试")
    public ApiResult<PageResponse<OrderResDTO>> list(
            @Parameter(description = "当前页码") @RequestParam(defaultValue = "1") Integer currentPage,
            @Parameter(description = "每页大小") @RequestParam(defaultValue = "10") Integer pageSize,
            @Parameter(description = "订单状态") @RequestParam(required = false) Integer status) {
        if (currentPage != null && currentPage < 1) {
            throw new com.instancescale.model.exception.InstanceScaleException(
                    com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER, "页码必须大于0");
        }
        if (pageSize != null && pageSize < 1) {
            throw new com.instancescale.model.exception.InstanceScaleException(
                    com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER, "每页至少1条");
        }
        if (pageSize != null && pageSize > 200) {
            throw new com.instancescale.model.exception.InstanceScaleException(
                    com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER, "每页最多200条");
        }
        PageResponse<OrderResDTO> page = orderApiService.list(currentPage, pageSize, status);
        return ApiResult.success(page);
    }

    @Override
    @Operation(summary = "取消订单", description = "取消待支付订单并回补库存")
    @PostMapping("/cancel")
    @RequireUserLogin
    @RateLimit(key = "'order-cancel:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 20, windowSeconds = 60, message = "取消过于频繁，请稍后再试")
    public ApiResult<VoidResDto> cancel(@Parameter(description = "订单ID") @RequestParam Long id) {
        orderApiService.cancel(id);
        return ApiResult.success(VoidResDto.VOID);
    }

    @Override
    @Operation(summary = "支付订单", description = "待支付订单走支付通道。未指定 channel 时默认 mock")
    @PostMapping("/pay")
    @RequireUserLogin
    @RateLimit(key = "'order-pay:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 20, windowSeconds = 60, message = "支付过于频繁，请稍后再试")
    public ApiResult<VoidResDto> pay(
            @Parameter(description = "订单ID") @RequestParam Long id,
            @Parameter(description = "支付通道，默认 mock") @RequestParam(required = false) String channel) {
        orderApiService.pay(id, channel);
        return ApiResult.success(VoidResDto.VOID);
    }

    @Override
    @Operation(summary = "模拟发货", description = "已支付订单标记为已发货")
    @PostMapping("/ship")
    @RequireUserLogin
    @RateLimit(key = "'order-ship:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 20, windowSeconds = 60, message = "发货过于频繁，请稍后再试")
    public ApiResult<VoidResDto> ship(@Parameter(description = "订单ID") @RequestParam Long id) {
        orderApiService.ship(id);
        return ApiResult.success(VoidResDto.VOID);
    }

    @Override
    @Operation(summary = "确认收货", description = "已发货订单标记为已完成")
    @PostMapping("/complete")
    @RequireUserLogin
    @RateLimit(key = "'order-complete:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 20, windowSeconds = 60, message = "确认收货过于频繁，请稍后再试")
    public ApiResult<VoidResDto> complete(@Parameter(description = "订单ID") @RequestParam Long id) {
        orderApiService.complete(id);
        return ApiResult.success(VoidResDto.VOID);
    }
}
