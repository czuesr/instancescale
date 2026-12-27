package com.instancescale.template.service.api.order.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.instancescale.common.context.UserContext;
import com.instancescale.lock.annotation.PreventDuplication;
import com.instancescale.model.api.request.PageRequest;
import com.instancescale.model.api.response.PageResponse;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageTemplate;
import com.instancescale.template.dto.req.order.OrderCreateDTO;
import com.instancescale.template.dto.res.order.OrderResDTO;
import com.instancescale.template.enums.OrderStatusEnum;
import com.instancescale.template.enums.ProductStatusEnum;
import com.instancescale.template.mq.body.OrderCreatedMqBody;
import com.instancescale.template.mq.constants.MqConstants;
import com.instancescale.template.persistence.dao.OrderDao;
import com.instancescale.template.persistence.dao.ProductDao;
import com.instancescale.template.payment.PaymentCharge;
import com.instancescale.template.payment.PaymentGateway;
import com.instancescale.template.persistence.po.OrderPo;
import com.instancescale.template.persistence.po.ProductPo;
import com.instancescale.template.service.api.order.OrderApiService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 订单服务实现
 * <p>
 * 演示框架核心特性：
 * 1. @PreventDuplication - 防重复提交，基于 Redis 分布式锁
 * 2. LocalMessageTemplate - 本地消息表，保证消息最终一致性
 * 3. @Transactional - 事务管理
 * </p>
 *
 * @author instancescale-template
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderApiServiceImpl implements OrderApiService {

    private final OrderDao orderDao;
    private final ProductDao productDao;
    private final LocalMessageTemplate localMessageTemplate;
    private final RocketMQProperties rocketMQProperties;
    private final PaymentGateway paymentGateway;

    private static final String ORDER_TOPIC = MqConstants.ORDER_TOPIC_NAME;
    private static final String ORDER_TAG = MqConstants.ORDER_CREATED_TAG;

    /**
     * 创建订单
     * <p>
     * 同一事务内：校验商品、扣库存、落订单、写入本地消息表。
     * 事务提交后由中继任务把消息发到 RocketMQ。
     * </p>
     *
     * @param req 订单创建请求参数
     * @return 订单ID
     */
    @Override
    @PreventDuplication(
            value = "'order:' + T(com.instancescale.common.context.UserContext).get().userNo + ':' + #req.productId",
            expireSeconds = 3,
            message = "订单正在创建中，请勿重复提交"
    )
    @Transactional(rollbackFor = Exception.class)
    public Long create(OrderCreateDTO req) {
        log.info("开始创建订单: productId={}, quantity={}", req.getProductId(), req.getQuantity());

        if (req.getProductId() == null || req.getProductId() < 1) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "商品ID不合法");
        }
        ProductPo product = productDao.getById(req.getProductId());
        if (product == null) {
            throw new InstanceScaleException(BaseErrorCode.RESOURCE_NOT_FOUND, "商品不存在");
        }
        if (!ProductStatusEnum.visible(product.getStatus())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "商品未上架");
        }
        if (product.getStatus() == ProductStatusEnum.SOLD_OUT.getCode()) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "商品已售罄");
        }
        if (product.getStock() == null || product.getStock() < req.getQuantity()) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "库存不足");
        }
        if (!productDao.updateStock(product.getId(), -req.getQuantity())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "库存不足");
        }

        String orderNo = generateOrderNo();
        OrderPo orderPo = buildOrderPo(orderNo, req, product);
        orderDao.save(orderPo);

        log.info("订单创建成功: orderId={}, orderNo={}", orderPo.getId(), orderNo);

        String messageId = UUID.randomUUID().toString().replace("-", "");
        localMessageTemplate.sendInTransaction(
                messageId,
                orderNo,
                rocketMQProperties.resolveTopic(ORDER_TOPIC),
                ORDER_TAG,
                buildOrderMessageBody(orderPo, messageId),
                () -> log.info("订单消息本地事务执行完成: orderNo={}", orderNo)
        );

        log.info("订单消息已保存到本地消息表: messageId={}, orderNo={}", messageId, orderNo);
        return orderPo.getId();
    }

    @Override
    public OrderResDTO get(Long id) {
        if (id == null || id < 1) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "订单ID不合法");
        }
        OrderPo orderPo = orderDao.getById(id);
        if (orderPo == null || !currentUserNo().equals(orderPo.getUserNo())) {
            throw new InstanceScaleException(BaseErrorCode.RESOURCE_NOT_FOUND, "订单不存在");
        }
        return convertToResDTO(orderPo);
    }

    @Override
    public PageResponse<OrderResDTO> list(Integer currentPage, Integer pageSize, Integer status) {
        LambdaQueryWrapper<OrderPo> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(OrderPo::getUserNo, currentUserNo());
        if (status != null) {
            if (!OrderStatusEnum.isValid(status)) {
                throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "订单状态不合法");
            }
            wrapper.eq(OrderPo::getStatus, status);
        }
        wrapper.orderByDesc(OrderPo::getCreateTime);

        int pageNo = PageRequest.safeCurrentPage(currentPage);
        int size = PageRequest.safePageSize(pageSize);
        Page<OrderPo> page = new Page<>(pageNo, size);
        Page<OrderPo> result = (Page<OrderPo>) orderDao.page(page, wrapper);

        List<OrderResDTO> list = result.getRecords().stream()
                .map(this::convertToResDTO)
                .collect(Collectors.toList());

        return new PageResponse<>(pageNo, size, result.getTotal(), result.getPages(), list);
    }

    @Override
    @PreventDuplication(
            value = "'order-cancel:' + T(com.instancescale.common.context.UserContext).get().userNo + ':' + #id",
            expireSeconds = 3,
            message = "订单正在取消中，请勿重复提交"
    )
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        OrderPo orderPo = requireOwnOrder(id);
        if (!orderDao.casStatus(id, currentUserNo(), OrderStatusEnum.UNPAID.getCode(), OrderStatusEnum.CANCELLED.getCode())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "只有待支付订单可以取消");
        }
        if (orderPo.getProductId() != null && orderPo.getQuantity() != null) {
            productDao.updateStock(orderPo.getProductId(), orderPo.getQuantity());
        }
        log.info("订单已取消: orderId={}, orderNo={}", orderPo.getId(), orderPo.getOrderNo());
    }

    @Override
    @PreventDuplication(
            value = "'order-pay:' + T(com.instancescale.common.context.UserContext).get().userNo + ':' + #id",
            expireSeconds = 3,
            message = "订单正在支付中，请勿重复提交"
    )
    @Transactional(rollbackFor = Exception.class)
    public void pay(Long id) {
        pay(id, null);
    }

    @Override
    @PreventDuplication(
            value = "'order-pay:' + T(com.instancescale.common.context.UserContext).get().userNo + ':' + #id",
            expireSeconds = 3,
            message = "订单正在支付中，请勿重复提交"
    )
    @Transactional(rollbackFor = Exception.class)
    public void pay(Long id, String channel) {
        OrderPo orderPo = requireOwnOrder(id);
        if (orderPo.getStatus() == null || orderPo.getStatus() != OrderStatusEnum.UNPAID.getCode()) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "只有待支付订单可以支付");
        }
        paymentGateway.charge(new PaymentCharge(
                orderPo.getOrderNo(),
                orderPo.getUserNo(),
                orderPo.getTotalAmount(),
                channel
        ));
        if (!orderDao.casStatus(id, currentUserNo(), OrderStatusEnum.UNPAID.getCode(), OrderStatusEnum.PAID.getCode())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "只有待支付订单可以支付");
        }
        log.info("订单已支付: orderId={}, orderNo={}", id, orderPo.getOrderNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ship(Long id) {
        requireOwnOrder(id);
        if (!orderDao.casStatus(id, currentUserNo(), OrderStatusEnum.PAID.getCode(), OrderStatusEnum.SHIPPED.getCode())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "只有已支付订单可以发货");
        }
        log.info("订单已发货: orderId={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void complete(Long id) {
        requireOwnOrder(id);
        if (!orderDao.casStatus(id, currentUserNo(), OrderStatusEnum.SHIPPED.getCode(), OrderStatusEnum.COMPLETED.getCode())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "只有已发货订单可以确认收货");
        }
        log.info("订单已完成: orderId={}", id);
    }

    private OrderPo requireOwnOrder(Long id) {
        if (id == null || id < 1) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "订单ID不合法");
        }
        OrderPo orderPo = orderDao.getById(id);
        if (orderPo == null || !currentUserNo().equals(orderPo.getUserNo())) {
            throw new InstanceScaleException(BaseErrorCode.RESOURCE_NOT_FOUND, "订单不存在");
        }
        return orderPo;
    }

    private String generateOrderNo() {
        String timestamp = OffsetDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return "ORD" + timestamp + random;
    }

    /**
     * 用商品快照填充订单必填字段。
     * <p>订单归属取当前登录用户 {@link UserContext}。</p>
     */
    private OrderPo buildOrderPo(String orderNo, OrderCreateDTO req, ProductPo product) {
        OrderPo orderPo = new OrderPo();
        orderPo.setOrderNo(orderNo);
        orderPo.setUserNo(currentUserNo());
        orderPo.setProductId(product.getId());
        orderPo.setProductName(product.getProductName());
        orderPo.setUnitPrice(product.getPrice());
        orderPo.setQuantity(req.getQuantity());
        orderPo.setTotalAmount(product.getPrice().multiply(BigDecimal.valueOf(req.getQuantity())));
        orderPo.setAddress(req.getAddress());
        orderPo.setRemark(req.getRemark());
        orderPo.setStatus(OrderStatusEnum.UNPAID.getCode());
        return orderPo;
    }

    private static String currentUserNo() {
        UserContext context = UserContext.get();
        if (context == null || !StringUtils.hasText(context.getUserNo())) {
            throw new InstanceScaleException(BaseErrorCode.USER_NOT_LOGIN);
        }
        return context.getUserNo();
    }

    /**
     * 使用可反序列化的 {@link HashMap}，避免 {@code Map.of} 的不可变实现类无法被 Jackson 还原。
     */
    private OrderCreatedMqBody buildOrderMessageBody(OrderPo orderPo, String messageId) {
        OrderCreatedMqBody body = new OrderCreatedMqBody();
        body.setMessageId(messageId);
        body.setOrderNo(orderPo.getOrderNo());
        body.setUserNo(orderPo.getUserNo());
        body.setProductId(orderPo.getProductId());
        body.setQuantity(orderPo.getQuantity());
        body.setTotalAmount(orderPo.getTotalAmount());
        body.setCreateTime(OffsetDateTime.now(ZoneOffset.UTC).toString());
        return body;
    }

    private OrderResDTO convertToResDTO(OrderPo po) {
        OrderResDTO dto = new OrderResDTO();
        dto.setId(po.getId());
        dto.setOrderNo(po.getOrderNo());
        dto.setUserNo(po.getUserNo());
        dto.setProductId(po.getProductId());
        dto.setProductName(po.getProductName());
        dto.setUnitPrice(po.getUnitPrice());
        dto.setQuantity(po.getQuantity());
        dto.setTotalAmount(po.getTotalAmount());
        dto.setStatus(po.getStatus());
        dto.setStatusDesc(getStatusDesc(po.getStatus()));
        dto.setAddress(po.getAddress());
        dto.setRemark(po.getRemark());
        dto.setCreateTime(po.getCreateTime());
        dto.setModifyTime(po.getModifyTime());
        dto.setPayTime(po.getPayTime());
        dto.setDeliverTime(po.getDeliverTime());
        dto.setCompleteTime(po.getCompleteTime());
        return dto;
    }

    private String getStatusDesc(Integer status) {
        OrderStatusEnum statusEnum = OrderStatusEnum.fromCode(status);
        return statusEnum == null ? "未知" : statusEnum.getDesc();
    }
}
