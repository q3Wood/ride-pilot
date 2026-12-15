package com.ridepilot.backend.vo.chat;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "AI 对话统一返回视图")
public class ChatReplyVO {

    @Schema(description = "会话ID")
    private String threadId;

    @Schema(description = "状态: completed=已完成, interrupted=等待人工确认")
    private String status;

    @Schema(description = "AI 回复或确认提示文本")
    private String reply;

    @Schema(description = "HITL 中断负载（仅 status=interrupted 时有值）")
    private Map<String, Object> interruptPayload;
}
