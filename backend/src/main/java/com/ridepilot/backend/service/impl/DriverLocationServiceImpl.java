package com.ridepilot.backend.service.impl;

import com.ridepilot.backend.common.RedisConstants;
import com.ridepilot.backend.common.UserContext;
import com.ridepilot.backend.dto.driver.DriverLocationDTO;
import com.ridepilot.backend.exception.BusinessException;
import com.ridepilot.backend.service.DriverLocationService;
import com.ridepilot.backend.vo.driver.NearbyDriverVO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DriverLocationServiceImpl implements DriverLocationService {

    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void reportLocation(DriverLocationDTO dto) {
        Long driverId = requireDriverId();

        // 1. 写入/更新 Redis GEO 位置池
        Point point = new Point(dto.getLng().doubleValue(), dto.getLat().doubleValue());
        stringRedisTemplate.opsForGeo().add(RedisConstants.DRIVER_GEO_KEY, point, String.valueOf(driverId));

        // 2. 写入/续期成员级心跳 Key（解决 GEO 无法针对单个成员设 TTL 的问题）
        stringRedisTemplate.opsForValue().set(
                RedisConstants.DRIVER_HEARTBEAT_PREFIX + driverId,
                "1",
                Duration.ofSeconds(RedisConstants.DRIVER_HEARTBEAT_TTL_SECONDS)
        );
    }

    @Override
    public void offline() {
        Long driverId = requireDriverId();
        stringRedisTemplate.opsForGeo().remove(RedisConstants.DRIVER_GEO_KEY, String.valueOf(driverId));
        stringRedisTemplate.delete(RedisConstants.DRIVER_HEARTBEAT_PREFIX + driverId);
    }

    @Override
    public List<NearbyDriverVO> findNearbyDrivers(Double lng, Double lat, Double radiusKm, Integer limit) {
        Circle within = new Circle(new Point(lng, lat), new Distance(radiusKm, Metrics.KILOMETERS));
        // 多取一倍候选，防止部分司机心跳刚过期导致有效数量不足
        RedisGeoCommands.GeoRadiusCommandArgs args = RedisGeoCommands.GeoRadiusCommandArgs
                .newGeoRadiusArgs()
                .includeDistance()
                .includeCoordinates()
                .sortAscending()
                .limit(limit * 2L);

        GeoResults<RedisGeoCommands.GeoLocation<String>> results =
                stringRedisTemplate.opsForGeo().radius(RedisConstants.DRIVER_GEO_KEY, within, args);

        if (results == null || results.getContent().isEmpty()) {
            return Collections.emptyList();
        }

        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> candidates = results.getContent();

        // 1. 批量拼出所有候选司机的心跳 Key，一次 multiGet 查完（减少 Redis 网络往返）
        List<String> hbKeys = candidates.stream()
                .map(r -> RedisConstants.DRIVER_HEARTBEAT_PREFIX + r.getContent().getName())
                .toList();
        List<String> hbValues = stringRedisTemplate.opsForValue().multiGet(hbKeys);

        List<NearbyDriverVO> onlineDrivers = new ArrayList<>();
        List<String> expiredDriverIds = new ArrayList<>();

        // 2. 过滤掉心跳过期的“僵尸司机”
        for (int i = 0; i < candidates.size(); i++) {
            GeoResult<RedisGeoCommands.GeoLocation<String>> item = candidates.get(i);
            String driverIdStr = item.getContent().getName();
            boolean alive = hbValues != null && i < hbValues.size() && hbValues.get(i) != null;

            if (!alive) {
                expiredDriverIds.add(driverIdStr);
                continue;
            }

            if (onlineDrivers.size() < limit) {
                Point p = item.getContent().getPoint();
                double distKm = BigDecimal.valueOf(item.getDistance().getValue())
                        .setScale(2, RoundingMode.HALF_UP)
                        .doubleValue();
                onlineDrivers.add(new NearbyDriverVO(
                        Long.valueOf(driverIdStr),
                        distKm,
                        p != null ? p.getX() : null,
                        p != null ? p.getY() : null
                ));
            }
        }

        // 3. 惰性清理：把已经断线/心跳过期的司机从 GEO 池子移出
        if (!expiredDriverIds.isEmpty()) {
            stringRedisTemplate.opsForGeo().remove(RedisConstants.DRIVER_GEO_KEY, expiredDriverIds.toArray(String[]::new));
        }

        return onlineDrivers;
    }

    private Long requireDriverId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BusinessException("未获取到当前司机用户ID");
        }
        return userId;
    }
}
