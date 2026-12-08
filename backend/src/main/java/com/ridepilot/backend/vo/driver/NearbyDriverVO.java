package com.ridepilot.backend.vo.driver;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "附近在线司机视图")
public class NearbyDriverVO {

    @Schema(description = "司机ID")
    private Long driverId;

    @Schema(description = "距离(公里)")
    private Double distanceKm;

    @Schema(description = "司机经度")
    private Double lng;

    @Schema(description = "司机纬度")
    private Double lat;
}
