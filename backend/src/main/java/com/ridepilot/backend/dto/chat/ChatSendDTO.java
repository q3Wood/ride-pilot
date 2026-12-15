package com.ridepilot.backend.dto.chat;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "发送 AI 对话请求参数")
public class ChatSendDTO {

    @NotBlank(message = "会话ID不能为空")
    @Schema(description = "会话ID", example = "demo-thread-1")
    private String threadId;

    @NotBlank(message = "消息内容不能为空")
    @Schema(description = "用户输入内容", example = "帮我从五山打车去广州塔")
    private String message;
}
