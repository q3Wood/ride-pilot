package com.ridepilot.backend.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum CancelRoleEnum {

    USER(1, "乘客取消"),
    DRIVER(2, "司机取消"),
    SYSTEM(3, "系统超时取消");

    private final Integer code;
    private final String desc;
}
