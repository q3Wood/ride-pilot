package com.ridepilot.backend.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum OrderStatusEnum {

    CREATED(10, "已创建(待接单)"),
    ACCEPTED(20, "司机已接单"),
    ARRIVED(30, "司机已到达"),
    IN_PROGRESS(40, "行程中"),
    WAIT_PAY(50, "已完成待支付"),
    PAID(60, "已支付"),
    CANCELLED(90, "已取消");

    private final Integer code;
    private final String desc;
}
