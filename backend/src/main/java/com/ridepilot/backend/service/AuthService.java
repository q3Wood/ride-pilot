package com.ridepilot.backend.service;

import com.ridepilot.backend.dto.auth.LoginDTO;
import com.ridepilot.backend.dto.auth.RegisterDTO;
import com.ridepilot.backend.vo.auth.LoginVO;
import com.ridepilot.backend.vo.auth.UserInfoVO;

public interface AuthService {
    void register(RegisterDTO dto);
    LoginVO login(LoginDTO dto);
    void logout();
    UserInfoVO getCurrentUser();
}
