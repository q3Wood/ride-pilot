package com.ridepilot.backend.dto.order;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "取消订单参数")
public class OrderCancelDTO {

    @Size(max = 255, message = "取消原因不能超过255字")
    @Schema(description = "取消原因", example = "临时有事不需要用车了")
    private String cancelReason;
}
