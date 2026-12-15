package com.ridepilot.backend.controller;

import com.ridepilot.backend.client.AiServiceClient;
import com.ridepilot.backend.common.Result;
import com.ridepilot.backend.common.UserContext;
import com.ridepilot.backend.dto.chat.ChatResumeDTO;
import com.ridepilot.backend.dto.chat.ChatSendDTO;
import com.ridepilot.backend.exception.BusinessException;
import com.ridepilot.backend.vo.chat.ChatReplyVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Tag(name = "AI 智能调度对话模块", description = "由 Java 网关统一鉴权并转发至 Python LangGraph 服务")
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final AiServiceClient aiServiceClient;

    @Operation(summary = "发送 AI 对话消息")
    @PostMapping
    public Result<ChatReplyVO> chat(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody @Valid ChatSendDTO dto) {
        Long userId = requireUserId();
        return Result.success(aiServiceClient.chat(dto.getThreadId(), userId, dto.getMessage(), authorization));
    }

    @Operation(summary = "恢复 HITL 下单确认断点")
    @PostMapping("/resume")
    public Result<ChatReplyVO> resume(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody @Valid ChatResumeDTO dto) {
        Long userId = requireUserId();
        return Result.success(aiServiceClient.resume(dto.getThreadId(), userId, dto.getApproved(), authorization));
    }

    private Long requireUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BusinessException("未获取到当前用户ID");
        }
        return userId;
    }
}
