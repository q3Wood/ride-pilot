package com.ridepilot.backend.controller;

import com.ridepilot.backend.common.Result;
import com.ridepilot.backend.dto.auth.LoginDTO;
import com.ridepilot.backend.dto.auth.RegisterDTO;
import com.ridepilot.backend.service.AuthService;
import com.ridepilot.backend.vo.auth.LoginVO;
import com.ridepilot.backend.vo.auth.UserInfoVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Tag(name = "认证鉴权模块", description = "注册、登录、退出与当前用户信息")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "用户/司机注册")
    @PostMapping("/register")
    public Result<Void> register(@RequestBody @Valid RegisterDTO dto) {
        authService.register(dto);
        return Result.success();
    }

    @Operation(summary = "登录获取 JWT Token")
    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody @Valid LoginDTO dto) {
        return Result.success(authService.login(dto));
    }

    @Operation(summary = "退出登录")
    @PostMapping("/logout")
    public Result<Void> logout() {
        authService.logout();
        return Result.success();
    }

    @Operation(summary = "获取当前登录用户信息")
    @GetMapping("/me")
    public Result<UserInfoVO> getCurrentUser() {
        return Result.success(authService.getCurrentUser());
    }
}
