package com.ridepilot.backend.controller;

import com.ridepilot.backend.annotation.RequireRole;
import com.ridepilot.backend.common.Result;
import com.ridepilot.backend.dto.driver.DriverLocationDTO;
import com.ridepilot.backend.service.DriverLocationService;
import com.ridepilot.backend.vo.driver.NearbyDriverVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "司机定位与附近检索模块", description = "Redis GEO 位置上报、下线与附近在线司机检索")
@RestController
@RequestMapping("/api/drivers")
@RequiredArgsConstructor
public class DriverLocationController {

    private final DriverLocationService driverLocationService;

    @RequireRole("DRIVER")
    @Operation(summary = "司机上线/上报实时位置（刷新60秒心跳）")
    @PostMapping("/location")
    public Result<Void> reportLocation(@RequestBody @Valid DriverLocationDTO dto) {
        driverLocationService.reportLocation(dto);
        return Result.success();
    }

    @RequireRole("DRIVER")
    @Operation(summary = "司机主动下线")
    @PostMapping("/offline")
    public Result<Void> offline() {
        driverLocationService.offline();
        return Result.success();
    }

    @Operation(summary = "查询附近在线司机")
    @GetMapping("/nearby")
    public Result<List<NearbyDriverVO>> findNearbyDrivers(
            @RequestParam Double lng,
            @RequestParam Double lat,
            @RequestParam(defaultValue = "5.0") Double radiusKm,
            @RequestParam(defaultValue = "10") Integer limit) {
        return Result.success(driverLocationService.findNearbyDrivers(lng, lat, radiusKm, limit));
    }
}
