package com.ridepilot.backend.interceptors;

import com.ridepilot.backend.common.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.HashMap;
import java.util.Map;

/**
 * 开发期 Mock 认证拦截器（Phase 4 接入真 JWT 后替换此类即可）
 */
@Component
public class MockAuthInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 1. 从请求头读取模拟的用户信息（Swagger 或 Apifox 调试时可传，不传就用默认值）
        String userIdHeader = request.getHeader("X-User-Id");
        String roleHeader = request.getHeader("X-Role");

        Long userId = 1001L; // 默认测试乘客 ID
        if (StringUtils.hasText(userIdHeader)) {
            userId = Long.parseLong(userIdHeader.trim());
        }
        String role = StringUtils.hasText(roleHeader) ? roleHeader.trim() : "USER";

        // 2. 装进 Map，放进当前线程的 ThreadLocal 口袋（字段名完全对应你的 UserContext）
        Map<String, Object> userMap = new HashMap<>();
        userMap.put("userId", userId);
        userMap.put("username", "mock_user_" + userId);
        userMap.put("role", role);

        UserContext.set(userMap);
        return true; // 放行，继续往下执行 Controller
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 3. 请求彻底结束，必须清空当前线程的口袋，防止线程池复用导致串号/内存泄漏！
        UserContext.remove();
    }
}