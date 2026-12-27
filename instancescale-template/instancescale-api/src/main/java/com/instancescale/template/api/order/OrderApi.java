package com.instancescale.template.api.order;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.api.response.PageResponse;
import com.instancescale.model.api.response.VoidResDto;
import com.instancescale.template.dto.req.order.OrderCreateDTO;
import com.instancescale.template.dto.res.order.OrderResDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/**
 * 订单管理 API 接口定义
 * <p>
 * 本接口定义订单的创建、查询等核心能力。
 * 演示框架特性：Feign 远程调用、RocketMQ 消息队列
 * </p>
 *
 * @author instancescale-template
 */
@Tag(name = "订单管理", description = "订单创建、查询、列表等接口")
public interface OrderApi {

    /**
     * 创建订单
     * <p>
     * 演示 RocketMQ 事务消息：订单创建与消息发送保证最终一致性
     * 使用 @PreventDuplication 防止重复提交
     * </p>
     *
     * @param req 订单创建请求参数
     * @return 订单ID
     */
    @Operation(summary = "创建订单", description = "创建新订单，支持防重复提交和可靠消息")
    @PostMapping("/create")
    ApiResult<Long> create(@Valid @RequestBody OrderCreateDTO req);

    /**
     * 根据ID查询订单详情
     *
     * @param id 订单ID
     * @return 订单详情
     */
    @Operation(summary = "查询订单详情", description = "根据订单ID查询订单完整信息")
    @GetMapping("/get")
    ApiResult<OrderResDTO> get(@Parameter(description = "订单ID") @RequestParam Long id);

    /**
     * 查询订单列表（分页）
     *
     * @param currentPage 当前页码
     * @param pageSize    每页大小
     * @param status      订单状态（可选筛选条件）
     * @return 分页订单列表
     */
    @Operation(summary = "查询订单列表", description = "分页查询订单列表")
    @GetMapping("/list")
    ApiResult<PageResponse<OrderResDTO>> list(
            @Parameter(description = "当前页码") @RequestParam(defaultValue = "1") Integer currentPage,
            @Parameter(description = "每页大小") @RequestParam(defaultValue = "10") Integer pageSize,
            @Parameter(description = "订单状态") @RequestParam(required = false) Integer status);

    @Operation(summary = "取消订单", description = "取消待支付订单并回补库存")
    @PostMapping("/cancel")
    ApiResult<VoidResDto> cancel(@Parameter(description = "订单ID") @RequestParam Long id);

    @Operation(summary = "支付订单", description = "待支付订单走支付通道。未指定 channel 时默认 mock，成功后标记为已支付")
    @PostMapping("/pay")
    ApiResult<VoidResDto> pay(
            @Parameter(description = "订单ID") @RequestParam Long id,
            @Parameter(description = "支付通道，默认 mock") @RequestParam(required = false) String channel);

    @Operation(summary = "模拟发货", description = "已支付订单标记为已发货")
    @PostMapping("/ship")
    ApiResult<VoidResDto> ship(@Parameter(description = "订单ID") @RequestParam Long id);

    @Operation(summary = "确认收货", description = "已发货订单标记为已完成")
    @PostMapping("/complete")
    ApiResult<VoidResDto> complete(@Parameter(description = "订单ID") @RequestParam Long id);
}
