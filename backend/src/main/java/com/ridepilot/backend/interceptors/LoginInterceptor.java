package com.ridepilot.backend.interceptors;

import com.ridepilot.backend.annotation.RequireRole;
import com.ridepilot.backend.common.RedisConstants;
import com.ridepilot.backend.common.UserContext;
import com.ridepilot.backend.exception.BusinessException;
import com.ridepilot.backend.utils.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class LoginInterceptor implements HandlerInterceptor {

    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 1. 跨域预检请求直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        // 非 Controller 方法（如静态资源）直接放行
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        // 2. 提取并校验 Bearer Token + Redis 双重校验
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new BusinessException(401, "请先登录");
        }

        String token = authHeader.substring(7);
        Map<String, Object> claims = JwtUtil.parseToken(token);
        Long userId = Long.valueOf(claims.get("userId").toString());

        String redisKey = RedisConstants.LOGIN_TOKEN_PREFIX + userId;
        String activeToken = stringRedisTemplate.opsForValue().get(redisKey);
        if (!token.equals(activeToken)) {
            throw new BusinessException(401, "登录状态已失效或已在其他设备登录，请重新登录");
        }

        // 3. 滑动窗口续期：剩余不足 24 小时则续期至 7 天
        Long remainHours = stringRedisTemplate.getExpire(redisKey, TimeUnit.HOURS);
        if (remainHours != null && remainHours < 24) {
            stringRedisTemplate.expire(redisKey, RedisConstants.LOGIN_TOKEN_TTL_DAYS, TimeUnit.DAYS);
        }

        UserContext.set(claims);

        // 4. 校验 @RequireRole 角色权限（方法优先于类）
        RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (requireRole == null) {
            requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
        }
        if (requireRole != null) {
            String currentRole = UserContext.getRole();
            boolean allowed = Arrays.stream(requireRole.value())
                    .anyMatch(r -> r.equalsIgnoreCase(currentRole));
            if (!allowed) {
                throw new BusinessException(403, "权限不足，当前角色无法访问该接口");
            }
        }

        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.remove();
    }
}
