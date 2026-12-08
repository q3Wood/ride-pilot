package com.ridepilot.backend.controller;

import com.ridepilot.backend.common.Result;
import com.ridepilot.backend.common.UserContext;
import org.apache.catalina.User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/test")
public class TestController {
    @GetMapping
    public Result<Long> test() {
        return Result.success(UserContext.getUserId());
    }
}
