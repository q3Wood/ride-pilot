package com.ridepilot.backend.vo.auth;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserInfoVO {
    private Long userId;
    private String username;
    private String phone;
    private String role;
}
