package com.ridepilot.backend.client;

import com.ridepilot.backend.exception.BusinessException;
import com.ridepilot.backend.vo.chat.ChatReplyVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class AiServiceClient {

    private final RestClient aiRestClient;

    /** 对接 Python FastAPI 的 snake_case 返回结构 */
    private record PythonChatResponse(
            String thread_id,
            String status,
            String reply,
            Map<String, Object> interrupt_payload
    ) {}

    public ChatReplyVO chat(String threadId, Long userId, String message, String authToken) {
        Map<String, Object> body = Map.of(
                "thread_id", threadId,
                "user_id", userId,
                "message", message,
                "auth_token", authToken == null ? "" : authToken
        );
        return postToAi("/api/ai/chat", body);
    }

    public ChatReplyVO resume(String threadId, Long userId, Boolean approved, String authToken) {
        Map<String, Object> body = Map.of(
                "thread_id", threadId,
                "user_id", userId,
                "approved", approved,
                "auth_token", authToken == null ? "" : authToken
        );
        return postToAi("/api/ai/chat/resume", body);
    }

    private ChatReplyVO postToAi(String uri, Map<String, Object> body) {
        try {
            PythonChatResponse resp = aiRestClient.post()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(PythonChatResponse.class);
            if (resp == null) {
                throw new BusinessException("AI 服务返回为空");
            }
            return new ChatReplyVO(resp.thread_id(), resp.status(), resp.reply(), resp.interrupt_payload());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("调用 AI 服务异常, uri={}", uri, e);
            throw new BusinessException("AI 助手暂时开小差了，请稍后再试");
        }
    }
}
