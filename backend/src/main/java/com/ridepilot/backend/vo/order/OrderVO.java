package com.ridepilot.backend.vo.order;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "网约车订单详情视图")
public class OrderVO {

    @JsonFormat(shape = JsonFormat.Shape.STRING) // 防止前端丢失精度
    private Long orderId;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long userId;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long driverId;
    private Integer vehicleType;
    private Integer isReservation;
    private Integer isExpedited;
    private String safetyCode;

    private Integer orderStatus;
    private String orderStatusDesc;

    private Integer cancelRole;
    private String cancelReason;

    private String startAddress;
    private BigDecimal startLat;
    private BigDecimal startLng;
    private String endAddress;
    private BigDecimal endLat;
    private BigDecimal endLng;

    private BigDecimal estDistance;
    private BigDecimal estPrice;
    private BigDecimal realDistance;
    private BigDecimal realPrice;

    private LocalDateTime createTime;
    private LocalDateTime scheduledTime;
    private LocalDateTime driverAcceptTime;
    private LocalDateTime driverArriveTime;
    private LocalDateTime pickupTime;
    private LocalDateTime finishTime;
    private LocalDateTime payTime;
}
