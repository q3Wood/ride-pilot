package com.ridepilot.backend.vo.order;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "价格预估结果视图")
public class PriceEstimateVO {

    @Schema(description = "预估里程(Km)")
    private BigDecimal estDistance;

    @Schema(description = "预估一口价(元)")
    private BigDecimal estPrice;

    @Schema(description = "车辆类型")
    private Integer vehicleType;

    @Schema(description = "是否加急")
    private Integer isExpedited;
}
