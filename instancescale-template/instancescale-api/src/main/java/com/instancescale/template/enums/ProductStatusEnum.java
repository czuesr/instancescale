package com.instancescale.template.enums;

/**
 * 商品状态。
 */
public enum ProductStatusEnum {

    ON_SHELF(1, "上架"),
    OFF_SHELF(2, "下架"),
    SOLD_OUT(3, "售罄");

    private final int code;
    private final String desc;

    ProductStatusEnum(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    public static boolean visible(Integer status) {
        return status != null && (status == ON_SHELF.code || status == SOLD_OUT.code);
    }
}
