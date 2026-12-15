package com.ridepilot.backend.dto.chat;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "恢复 AI 下单确认断点参数")
public class ChatResumeDTO {

    @NotBlank(message = "会话ID不能为空")
    @Schema(description = "中断的会话ID", example = "demo-thread-1")
    private String threadId;

    @NotNull(message = "确认结果不能为空")
    @Schema(description = "true=确认下单, false=取消下单", example = "true")
    private Boolean approved;
}
