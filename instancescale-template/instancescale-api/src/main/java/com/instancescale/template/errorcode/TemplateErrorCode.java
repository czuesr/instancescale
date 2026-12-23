package com.instancescale.template.errorcode;

import com.instancescale.model.errorcode.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 模板业务错误码。
 * <p>只声明错误码与文案，不抛异常、不规定调用方处理方式。</p>
 */
@Getter
@AllArgsConstructor
public enum TemplateErrorCode implements ErrorCode {
    OK("0", "成功"),
    SERVICE_ERROR("500", "服务异常"),
    USER_NOT_EXIST("1001", "用户不存在"),
    USER_ALREADY_EXISTS("1002", "用户已存在"),
    USER_STATUS_FROZEN("1003", "用户已冻结"),
    PRODUCT_NOT_EXIST("2001", "商品不存在"),
    PRODUCT_STOCK_NOT_ENOUGH("2002", "商品库存不足"),
    ORDER_NOT_EXIST("3001", "订单不存在"),
    ORDER_STATUS_ERROR("3002", "订单状态异常"),
    ;

    private final String errorCode;
    private final String errorMsg;
}
