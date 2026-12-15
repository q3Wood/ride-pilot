package com.ridepilot.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.ridepilot.backend.common.RedisConstants;
import com.ridepilot.backend.common.UserContext;
import com.ridepilot.backend.dto.auth.LoginDTO;
import com.ridepilot.backend.dto.auth.RegisterDTO;
import com.ridepilot.backend.entity.User;
import com.ridepilot.backend.exception.BusinessException;
import com.ridepilot.backend.mapper.UserMapper;
import com.ridepilot.backend.service.AuthService;
import com.ridepilot.backend.utils.JwtUtil;
import com.ridepilot.backend.vo.auth.LoginVO;
import com.ridepilot.backend.vo.auth.UserInfoVO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Override
    public void register(RegisterDTO dto) {
        Long count = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, dto.getUsername())
        );
        if (count > 0) {
            throw new BusinessException("用户名已存在");
        }

        User user = new User();
        user.setUserId(IdWorker.getId());
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setPhone(dto.getPhone());
        user.setRole(dto.getRole().toUpperCase());
        user.setStatus(1);
        userMapper.insert(user);
    }

    @Override
    public LoginVO login(LoginDTO dto) {
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, dto.getUsername())
        );
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new BusinessException("用户名或密码错误");
        }
        if (!Objects.equals(user.getStatus(), 1)) {
            throw new BusinessException("该账号已被禁用，请联系管理员");
        }

        // 更新最后登录时间
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId())
                .set(User::getLastLoginTime, LocalDateTime.now())
        );

        // 生成 JWT 并写入 Redis（7天有效期，用于退出/踢下线与滑动续期）
        String token = JwtUtil.createToken(user.getUserId(), user.getUsername(), user.getRole());
        stringRedisTemplate.opsForValue().set(
                RedisConstants.LOGIN_TOKEN_PREFIX + user.getUserId(),
                token,
                RedisConstants.LOGIN_TOKEN_TTL_DAYS,
                TimeUnit.DAYS
        );

        return new LoginVO(token, user.getUserId(), user.getUsername(), user.getRole());
    }

    @Override
    public void logout() {
        Long userId = UserContext.getUserId();
        if (userId != null) {
            stringRedisTemplate.delete(RedisConstants.LOGIN_TOKEN_PREFIX + userId);
        }
    }

    @Override
    public UserInfoVO getCurrentUser() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUserId, userId)
        );
        if (user == null) {
            throw new BusinessException(401, "用户不存在");
        }
        return new UserInfoVO(user.getUserId(), user.getUsername(), user.getPhone(), user.getRole());
    }
}
