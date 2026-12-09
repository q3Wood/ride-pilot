package com.ridepilot.backend.dto.order;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
@Schema(description = "司机核销安全码开始行程参数")
public class OrderStartDTO {

    @NotBlank(message = "安全码不能为空")
    @Pattern(regexp = "^\\d{4}$", message = "安全码必须为4位数字")
    @Schema(description = "乘客提供的4位上车安全码", example = "5808")
    private String safetyCode;
}
