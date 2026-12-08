package com.ridepilot.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("rp_ride_order")
public class RideOrder {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long orderId;

    private Long userId;

    private Long driverId;

    private Integer vehicleType;

    private Integer isReservation;

    private Integer isExpedited;

    private String safetyCode;

    private Integer orderStatus;

    private Integer cancelRole;

    private String cancelReason;

    private LocalDateTime createTime;

    private LocalDateTime scheduledTime;

    private LocalDateTime driverAcceptTime;

    private LocalDateTime driverArriveTime;

    private LocalDateTime pickupTime;

    private LocalDateTime finishTime;

    private LocalDateTime payTime;

    private String startAddress;

    private BigDecimal startLat;

    private BigDecimal startLng;

    private String endAddress;

    private BigDecimal endLat;

    private BigDecimal endLng;

    private BigDecimal estDistance;

    private BigDecimal realDistance;

    private BigDecimal estPrice;

    private BigDecimal realPrice;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
