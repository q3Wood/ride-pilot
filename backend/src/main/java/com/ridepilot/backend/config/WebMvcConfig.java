package com.ridepilot.backend.config;

import com.ridepilot.backend.interceptors.MockAuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final MockAuthInterceptor mockAuthInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(mockAuthInterceptor)
                // 拦截所有 /api 开头的业务接口
                .addPathPatterns("/api/**")
                // 放行登录注册接口（给以后留位置）以及 Swagger 文档、错误页
                .excludePathPatterns(
                        "/api/auth/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/v3/api-docs/**",
                        "/error"
                );
    }
}