package com.ridepilot.backend.dto.order;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "创建网约车订单参数")
public class OrderCreateDTO {

    @NotBlank(message = "起点地址不能为空")
    @Schema(description = "起点地址", example = "华南农业大学五山地铁站A口")
    private String startAddress;

    @NotNull(message = "起点纬度不能为空")
    @DecimalMin(value = "-90.0", message = "纬度范围不正确")
    @DecimalMax(value = "90.0", message = "纬度范围不正确")
    @Schema(description = "起点纬度", example = "23.157900")
    private BigDecimal startLat;

    @NotNull(message = "起点经度不能为空")
    @DecimalMin(value = "-180.0", message = "经度范围不正确")
    @DecimalMax(value = "180.0", message = "经度范围不正确")
    @Schema(description = "起点经度", example = "113.356800")
    private BigDecimal startLng;

    @NotBlank(message = "终点地址不能为空")
    @Schema(description = "终点地址", example = "广州塔地铁站")
    private String endAddress;

    @NotNull(message = "终点纬度不能为空")
    @DecimalMin(value = "-90.0", message = "纬度范围不正确")
    @DecimalMax(value = "90.0", message = "纬度范围不正确")
    @Schema(description = "终点纬度", example = "23.106400")
    private BigDecimal endLat;

    @NotNull(message = "终点经度不能为空")
    @DecimalMin(value = "-180.0", message = "经度范围不正确")
    @DecimalMax(value = "180.0", message = "经度范围不正确")
    @Schema(description = "终点经度", example = "113.324500")
    private BigDecimal endLng;

    @Min(value = 1, message = "车辆类型不合法")
    @Max(value = 3, message = "车辆类型不合法")
    @Schema(description = "车辆类型: 1-快车, 2-优享, 3-专车", example = "1")
    private Integer vehicleType = 1;

    @Schema(description = "是否为预约单: 0-否, 1-是", example = "0")
    private Integer isReservation = 0;

    @Schema(description = "预约上车时间(预约单必填)")
    private LocalDateTime scheduledTime;

    @Schema(description = "是否加急: 0-否, 1-是", example = "0")
    private Integer isExpedited = 0;
}
