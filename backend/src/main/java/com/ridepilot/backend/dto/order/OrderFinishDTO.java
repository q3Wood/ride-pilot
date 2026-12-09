package com.ridepilot.backend.dto.order;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "司机结束行程参数（可不传，默认按预估里程结算）")
public class OrderFinishDTO {

    @DecimalMin(value = "0.1", message = "实际里程不能小于0.1公里")
    @Schema(description = "实际行驶里程(Km)，不传则默认取预估里程", example = "8.50")
    private BigDecimal realDistance;
}
