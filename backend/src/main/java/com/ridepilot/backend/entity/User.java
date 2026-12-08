package com.ridepilot.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("rp_user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String username;

    private String phone;

    private String email;

    @JsonIgnore
    private String password;

    private String role;

    private Integer status;

    @TableLogic
    private Integer isDeleted;

    private LocalDateTime lastLoginTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
