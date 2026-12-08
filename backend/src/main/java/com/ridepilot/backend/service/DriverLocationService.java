package com.ridepilot.backend.service;

import com.ridepilot.backend.dto.driver.DriverLocationDTO;
import com.ridepilot.backend.vo.driver.NearbyDriverVO;

import java.util.List;

public interface DriverLocationService {

    /** 司机上报位置并续期心跳 */
    void reportLocation(DriverLocationDTO dto);

    /** 司机主动下线 */
    void offline();

    /** 查询指定坐标附近的在线司机 */
    List<NearbyDriverVO> findNearbyDrivers(Double lng, Double lat, Double radiusKm, Integer limit);
}
