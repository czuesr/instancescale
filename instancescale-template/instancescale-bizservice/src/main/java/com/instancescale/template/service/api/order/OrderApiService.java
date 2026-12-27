package com.instancescale.template.service.api.order;

import com.instancescale.model.api.response.PageResponse;
import com.instancescale.template.dto.req.order.OrderCreateDTO;
import com.instancescale.template.dto.res.order.OrderResDTO;

/**
 * 订单服务接口
 * <p>
 * 定义订单业务的核心能力：创建、查询、支付、发货、完成与取消。
 * 实现类演示 @PreventDuplication、LocalMessageTemplate 等框架特性。
 * </p>
 *
 * @author instancescale-template
 */
public interface OrderApiService {

    /**
     * 创建订单
     * <p>
     * 演示框架特性：
     * 1. @PreventDuplication - 防止用户重复提交订单
     * 2. LocalMessageTemplate - 本地消息表，保证订单创建与消息发送的最终一致性
     * </p>
     *
     * @param req 订单创建请求参数
     * @return 订单ID
     */
    Long create(OrderCreateDTO req);

    /**
     * 根据ID查询订单详情
     *
     * @param id 订单ID
     * @return 订单详情
     */
    OrderResDTO get(Long id);

    /**
     * 查询订单列表（分页）
     *
     * @param currentPage 当前页码
     * @param pageSize    每页大小
     * @param status      订单状态（可选）
     * @return 分页订单列表
     */
    PageResponse<OrderResDTO> list(Integer currentPage, Integer pageSize, Integer status);

    /**
     * 取消待支付订单并回补库存。
     *
     * @param id 订单ID
     */
    void cancel(Long id);

    /**
     * 支付待支付订单。未指定通道时走默认 mock 通道。
     *
     * @param id 订单ID
     */
    void pay(Long id);

    /**
     * 按指定通道支付。通道实现见 {@code PaymentChannel}，默认 {@code mock}。
     *
     * @param id      订单ID
     * @param channel 支付通道，空则使用默认通道
     */
    void pay(Long id, String channel);

    /**
     * 模拟发货：已支付 → 已发货。
     *
     * @param id 订单ID
     */
    void ship(Long id);

    /**
     * 确认收货：已发货 → 已完成。
     *
     * @param id 订单ID
     */
    void complete(Long id);
}
