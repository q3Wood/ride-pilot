package com.ridepilot.backend.utils;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.ridepilot.backend.exception.BusinessException;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

public class JwtUtil {

    private static final String SECRET_KEY = "ridepilot_jwt_secret_key_2026";
    // JWT 自身签发 30 天，实际活跃生死由 Redis 的 7 天滑动窗口控制
    private static final long EXPIRE_TIME = 30L * 24 * 60 * 60 * 1000L;

    public static String createToken(Long userId, String username, String role) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("username", username);
        claims.put("role", role);

        return JWT.create()
                .withClaim("user", claims)
                .withExpiresAt(new Date(System.currentTimeMillis() + EXPIRE_TIME))
                .sign(Algorithm.HMAC256(SECRET_KEY));
    }

    public static Map<String, Object> parseToken(String token) {
        try {
            DecodedJWT decodedJWT = JWT.require(Algorithm.HMAC256(SECRET_KEY))
                    .build()
                    .verify(token);
            return decodedJWT.getClaim("user").asMap();
        } catch (Exception e) {
            throw new BusinessException(401, "登录凭证已过期或非法，请重新登录");
        }
    }
}
