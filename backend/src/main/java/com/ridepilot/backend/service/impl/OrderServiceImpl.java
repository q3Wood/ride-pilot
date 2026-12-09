package com.ridepilot.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ridepilot.backend.common.PageResult;
import com.ridepilot.backend.common.RedisConstants;
import com.ridepilot.backend.common.UserContext;
import com.ridepilot.backend.dto.order.OrderCancelDTO;
import com.ridepilot.backend.dto.order.OrderCreateDTO;
import com.ridepilot.backend.dto.order.OrderFinishDTO;
import com.ridepilot.backend.dto.order.OrderStartDTO;
import com.ridepilot.backend.dto.order.PriceEstimateDTO;
import com.ridepilot.backend.entity.RideOrder;
import com.ridepilot.backend.enums.CancelRoleEnum;
import com.ridepilot.backend.enums.OrderStatusEnum;
import com.ridepilot.backend.exception.BusinessException;
import com.ridepilot.backend.mapper.RideOrderMapper;
import com.ridepilot.backend.service.OrderService;
import com.ridepilot.backend.utils.RedisCacheHelper;
import com.ridepilot.backend.vo.order.OrderVO;
import com.ridepilot.backend.vo.order.PriceEstimateVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

@Service
@Slf4j
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final RideOrderMapper rideOrderMapper;

    private final StringRedisTemplate stringRedisTemplate;

    private final RedisCacheHelper redisCacheHelper;

    private static final DefaultRedisScript<Long> GRAB_ORDER_SCRIPT;

    static {
        GRAB_ORDER_SCRIPT = new DefaultRedisScript<>();
        GRAB_ORDER_SCRIPT.setLocation(new ClassPathResource("lua/grab_order.lua"));
        GRAB_ORDER_SCRIPT.setResultType(Long.class);
    }

    @Override
    public OrderVO createOrder(OrderCreateDTO dto) {
        Long currentUserId = requireCurrentUserId();

        // 如果是预约单，必须传预约时间
        if (Objects.equals(dto.getIsReservation(), 1) && dto.getScheduledTime() == null) {
            throw new BusinessException("预约单必须填写预约上车时间");
        }

        // 1. 计算预估里程（公里）与预估车费
        BigDecimal estDistance = calcDistanceKm(
                dto.getStartLat().doubleValue(), dto.getStartLng().doubleValue(),
                dto.getEndLat().doubleValue(), dto.getEndLng().doubleValue()
        );
        BigDecimal estPrice = calcEstimatePrice(estDistance, dto.getVehicleType(), dto.getIsExpedited());

        // 2. 组装订单实体
        RideOrder order = new RideOrder();
        order.setOrderId(IdWorker.getId()); // MyBatis-Plus 内置雪花算法生成业务订单号
        order.setUserId(currentUserId);
        order.setVehicleType(dto.getVehicleType() == null ? 1 : dto.getVehicleType());
        order.setIsReservation(dto.getIsReservation() == null ? 0 : dto.getIsReservation());
        order.setScheduledTime(dto.getScheduledTime());
        order.setIsExpedited(dto.getIsExpedited() == null ? 0 : dto.getIsExpedited());
        order.setSafetyCode(String.valueOf(ThreadLocalRandom.current().nextInt(1000, 10000)));
        order.setOrderStatus(OrderStatusEnum.CREATED.getCode());

        order.setStartAddress(dto.getStartAddress());
        order.setStartLat(dto.getStartLat());
        order.setStartLng(dto.getStartLng());
        order.setEndAddress(dto.getEndAddress());
        order.setEndLat(dto.getEndLat());
        order.setEndLng(dto.getEndLng());

        order.setEstDistance(estDistance);
        order.setEstPrice(estPrice);
        order.setCreateTime(LocalDateTime.now());

        // 3. 落库 MySQL
        rideOrderMapper.insert(order);

        // 放入 Redis 待抢单池
        String poolKey = RedisConstants.ORDER_POOL_PREFIX + order.getOrderId();
        Map<String, String> poolData = Map.of(
                "status", String.valueOf(OrderStatusEnum.CREATED.getCode()),
                "userId", String.valueOf(currentUserId),
                "driverId", ""
        );
        stringRedisTemplate.opsForHash().putAll(poolKey, poolData);
        stringRedisTemplate.expire(poolKey, Duration.ofSeconds(RedisConstants.ORDER_POOL_TTL_SECONDS));
        stringRedisTemplate.opsForSet().add(RedisConstants.ORDER_POOL_IDS_KEY, String.valueOf(order.getOrderId()));

        // 放入 ZSet 超时延迟队列（score = 过期时间戳）
        long expireAt = System.currentTimeMillis() + RedisConstants.ORDER_WAIT_TIMEOUT_SECONDS * 1000L;
        stringRedisTemplate.opsForZSet().add(
                RedisConstants.ORDER_DELAY_CANCEL_KEY,
                String.valueOf(order.getOrderId()),
                expireAt
        );

        return toVO(order);
    }

    @Override
    public OrderVO getOrderDetail(Long orderId) {
        Long currentUserId = requireCurrentUserId();

        RideOrder order = redisCacheHelper.queryWithMutex(
                RedisConstants.ORDER_DETAIL_CACHE_PREFIX,
                RedisConstants.ORDER_DETAIL_LOCK_PREFIX,
                orderId,
                RideOrder.class,
                id -> rideOrderMapper.selectOne(
                        new LambdaQueryWrapper<RideOrder>().eq(RideOrder::getOrderId, id)
                ),
                RedisConstants.ORDER_DETAIL_TTL_SECONDS
        );
        if (order == null) {
            throw new BusinessException("订单不存在: " + orderId);
        }

        boolean isPassenger = Objects.equals(order.getUserId(), currentUserId);
        boolean isDriver = Objects.equals(order.getDriverId(), currentUserId);
        if (!isPassenger && !isDriver) {
            throw new BusinessException("无权查看该订单");
        }
        return toVO(order);
    }

    @Override
    public PageResult<OrderVO> listMyOrders(Integer orderStatus, Integer pageNum, Integer pageSize) {
        Long currentUserId = requireCurrentUserId();

        Page<RideOrder> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<RideOrder> wrapper = new LambdaQueryWrapper<RideOrder>()
                .eq(RideOrder::getUserId, currentUserId)
                .eq(orderStatus != null, RideOrder::getOrderStatus, orderStatus)
                .orderByDesc(RideOrder::getCreateTime);

        Page<RideOrder> orderPage = rideOrderMapper.selectPage(page, wrapper);
        List<OrderVO> voList = orderPage.getRecords().stream().map(this::toVO).toList();
        return new PageResult<>(orderPage.getTotal(), voList);
    }

    @Override
    public OrderVO cancelOrder(Long orderId, OrderCancelDTO dto) {
        Long currentUserId = requireCurrentUserId();
        RideOrder order = getByOrderIdOrThrow(orderId);

        if (!Objects.equals(order.getUserId(), currentUserId)) {
            throw new BusinessException("只能取消自己发起的订单");
        }

        // 状态机校验：仅“已创建(10)”或“司机已接单(20)”阶段允许乘客取消
        Integer status = order.getOrderStatus();
        if (!Objects.equals(status, OrderStatusEnum.CREATED.getCode())
                && !Objects.equals(status, OrderStatusEnum.ACCEPTED.getCode())) {
            throw new BusinessException("当前订单状态不允许取消");
        }

        String reason = (dto != null && StringUtils.hasText(dto.getCancelReason()))
                ? dto.getCancelReason().trim()
                : "乘客主动取消";

        // 带状态条件更新，防止与司机接单并发冲突
        int updated = rideOrderMapper.update(null, new LambdaUpdateWrapper<RideOrder>()
                .eq(RideOrder::getOrderId, orderId)
                .in(RideOrder::getOrderStatus,
                        OrderStatusEnum.CREATED.getCode(),
                        OrderStatusEnum.ACCEPTED.getCode())
                .set(RideOrder::getOrderStatus, OrderStatusEnum.CANCELLED.getCode())
                .set(RideOrder::getCancelRole, CancelRoleEnum.USER.getCode())
                .set(RideOrder::getCancelReason, reason)
        );
        if (updated == 0) {
            throw new BusinessException("订单状态已变更，取消失败，请刷新重试");
        }

        // 同步清理 Redis 抢单池，防止司机抢到已取消订单
        stringRedisTemplate.delete(RedisConstants.ORDER_POOL_PREFIX + orderId);
        stringRedisTemplate.opsForSet().remove(RedisConstants.ORDER_POOL_IDS_KEY, String.valueOf(orderId));
        stringRedisTemplate.opsForZSet().remove(RedisConstants.ORDER_DELAY_CANCEL_KEY, String.valueOf(orderId));
        redisCacheHelper.evictWithDoubleDelete(RedisConstants.ORDER_DETAIL_CACHE_PREFIX + orderId);

        return toVO(getByOrderIdOrThrow(orderId));
    }

    @Override
    public List<OrderVO> listOrderPool() {
        Set<String> orderIdStrs = stringRedisTemplate.opsForSet().members(RedisConstants.ORDER_POOL_IDS_KEY);
        if (orderIdStrs == null || orderIdStrs.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = orderIdStrs.stream().map(Long::valueOf).toList();
        return rideOrderMapper.selectList(
                new LambdaQueryWrapper<RideOrder>()
                        .in(RideOrder::getOrderId, orderIds)
                        .eq(RideOrder::getOrderStatus, OrderStatusEnum.CREATED.getCode())
                        .orderByDesc(RideOrder::getCreateTime)
        ).stream().map(this::toVO).toList();
    }

    @Override
    public OrderVO grabOrder(Long orderId) {
        Long driverId = requireCurrentUserId();

        String poolKey = RedisConstants.ORDER_POOL_PREFIX + orderId;
        Long luaResult = stringRedisTemplate.execute(
                GRAB_ORDER_SCRIPT,
                List.of(poolKey, RedisConstants.ORDER_POOL_IDS_KEY),
                String.valueOf(driverId),
                String.valueOf(orderId)
        );

        if (luaResult == null || luaResult == -1L) {
            throw new BusinessException("订单不存在或已超时失效");
        }
        if (luaResult == -2L) {
            throw new BusinessException("不能抢自己发布的订单");
        }
        if (luaResult == 0L) {
            throw new BusinessException("手慢了，该订单已被其他司机抢走");
        }

        // Lua 原子抢单成功后，更新 MySQL 订单状态（依然带 status=10 条件兜底）
        LocalDateTime now = LocalDateTime.now();
        int updated = rideOrderMapper.update(null, new LambdaUpdateWrapper<RideOrder>()
                .eq(RideOrder::getOrderId, orderId)
                .eq(RideOrder::getOrderStatus, OrderStatusEnum.CREATED.getCode())
                .set(RideOrder::getDriverId, driverId)
                .set(RideOrder::getOrderStatus, OrderStatusEnum.ACCEPTED.getCode())
                .set(RideOrder::getDriverAcceptTime, now)
        );

        if (updated == 0) {
            throw new BusinessException("订单状态异常，抢单落库失败");
        }

        stringRedisTemplate.opsForZSet().remove(RedisConstants.ORDER_DELAY_CANCEL_KEY, String.valueOf(orderId));
        redisCacheHelper.evictWithDoubleDelete(RedisConstants.ORDER_DETAIL_CACHE_PREFIX + orderId);

        return toVO(getByOrderIdOrThrow(orderId));
    }

    @Override
    public void processExpiredOrders() {
        long now = System.currentTimeMillis();
        // 每次最多捞取 50 条已到期订单，防止单次任务阻塞
        Set<String> expiredOrderIds = stringRedisTemplate.opsForZSet().rangeByScore(
                RedisConstants.ORDER_DELAY_CANCEL_KEY, 0, now, 0, 50
        );
        if (expiredOrderIds == null || expiredOrderIds.isEmpty()) {
            return;
        }

        for (String orderIdStr : expiredOrderIds) {
            // 1. 原子抢占移除：多实例部署时，只有 ZREM 返回 1 的实例才有权处理，防止重复取消
            Long removed = stringRedisTemplate.opsForZSet().remove(RedisConstants.ORDER_DELAY_CANCEL_KEY, orderIdStr);
            if (removed == null || removed == 0) {
                continue;
            }

            Long orderId = Long.valueOf(orderIdStr);
            // 2. 带状态条件更新 MySQL（status 必须仍为 10，防与最后时刻抢单并发冲突）
            int updated = rideOrderMapper.update(null, new LambdaUpdateWrapper<RideOrder>()
                    .eq(RideOrder::getOrderId, orderId)
                    .eq(RideOrder::getOrderStatus, OrderStatusEnum.CREATED.getCode())
                    .set(RideOrder::getOrderStatus, OrderStatusEnum.CANCELLED.getCode())
                    .set(RideOrder::getCancelRole, CancelRoleEnum.SYSTEM.getCode())
                    .set(RideOrder::getCancelReason, "超时未接单，系统自动取消")
            );

            // 3. 如果 MySQL 确实取消成功，同步清理抢单池
            if (updated > 0) {
                stringRedisTemplate.delete(RedisConstants.ORDER_POOL_PREFIX + orderId);
                stringRedisTemplate.opsForSet().remove(RedisConstants.ORDER_POOL_IDS_KEY, orderIdStr);
                redisCacheHelper.evictWithDoubleDelete(RedisConstants.ORDER_DETAIL_CACHE_PREFIX + orderId);
                log.info("订单超时未接单，系统已自动取消, orderId={}", orderId);
            }
        }
    }

    @Override
    public PriceEstimateVO estimatePrice(PriceEstimateDTO dto) {
        int vehicleType = dto.getVehicleType() == null ? 1 : dto.getVehicleType();
        int isExpedited = dto.getIsExpedited() == null ? 0 : dto.getIsExpedited();

        BigDecimal estDistance = calcDistanceKm(
                dto.getStartLat().doubleValue(), dto.getStartLng().doubleValue(),
                dto.getEndLat().doubleValue(), dto.getEndLng().doubleValue()
        );
        BigDecimal estPrice = calcEstimatePrice(estDistance, vehicleType, isExpedited);
        return new PriceEstimateVO(estDistance, estPrice, vehicleType, isExpedited);
    }

    @Override
    public OrderVO getDriverCurrentOrder() {
        Long driverId = requireCurrentUserId();
        List<RideOrder> list = rideOrderMapper.selectList(
                new LambdaQueryWrapper<RideOrder>()
                        .eq(RideOrder::getDriverId, driverId)
                        .in(RideOrder::getOrderStatus,
                                OrderStatusEnum.ACCEPTED.getCode(),
                                OrderStatusEnum.ARRIVED.getCode(),
                                OrderStatusEnum.IN_PROGRESS.getCode())
                        .orderByDesc(RideOrder::getDriverAcceptTime)
                        .last("LIMIT 1")
        );
        return list.isEmpty() ? null : toVO(list.get(0));
    }

    @Override
    public OrderVO arriveOrder(Long orderId) {
        Long driverId = requireCurrentUserId();
        RideOrder order = getByOrderIdOrThrow(orderId);

        if (!Objects.equals(order.getDriverId(), driverId)) {
            throw new BusinessException("无权操作该订单");
        }
        if (!Objects.equals(order.getOrderStatus(), OrderStatusEnum.ACCEPTED.getCode())) {
            throw new BusinessException("当前订单状态不是已接单，无法确认到达");
        }

        LocalDateTime now = LocalDateTime.now();
        int updated = rideOrderMapper.update(null, new LambdaUpdateWrapper<RideOrder>()
                .eq(RideOrder::getOrderId, orderId)
                .eq(RideOrder::getDriverId, driverId)
                .eq(RideOrder::getOrderStatus, OrderStatusEnum.ACCEPTED.getCode())
                .set(RideOrder::getOrderStatus, OrderStatusEnum.ARRIVED.getCode())
                .set(RideOrder::getDriverArriveTime, now)
        );
        if (updated == 0) {
            throw new BusinessException("订单状态已变更，操作失败");
        }

        redisCacheHelper.evictWithDoubleDelete(RedisConstants.ORDER_DETAIL_CACHE_PREFIX + orderId);
        return toVO(getByOrderIdOrThrow(orderId));
    }

    @Override
    public OrderVO startOrder(Long orderId, OrderStartDTO dto) {
        Long driverId = requireCurrentUserId();
        RideOrder order = getByOrderIdOrThrow(orderId);

        if (!Objects.equals(order.getDriverId(), driverId)) {
            throw new BusinessException("无权操作该订单");
        }
        if (!Objects.equals(order.getOrderStatus(), OrderStatusEnum.ARRIVED.getCode())) {
            throw new BusinessException("请先确认到达上车点后再开始行程");
        }
        if (!Objects.equals(order.getSafetyCode(), dto.getSafetyCode().trim())) {
            throw new BusinessException("安全码错误，请核对乘客提供的4位数字");
        }

        LocalDateTime now = LocalDateTime.now();
        int updated = rideOrderMapper.update(null, new LambdaUpdateWrapper<RideOrder>()
                .eq(RideOrder::getOrderId, orderId)
                .eq(RideOrder::getDriverId, driverId)
                .eq(RideOrder::getOrderStatus, OrderStatusEnum.ARRIVED.getCode())
                .set(RideOrder::getOrderStatus, OrderStatusEnum.IN_PROGRESS.getCode())
                .set(RideOrder::getPickupTime, now)
        );
        if (updated == 0) {
            throw new BusinessException("订单状态已变更，操作失败");
        }

        redisCacheHelper.evictWithDoubleDelete(RedisConstants.ORDER_DETAIL_CACHE_PREFIX + orderId);
        return toVO(getByOrderIdOrThrow(orderId));
    }

    @Override
    public OrderVO finishOrder(Long orderId, OrderFinishDTO dto) {
        Long driverId = requireCurrentUserId();
        RideOrder order = getByOrderIdOrThrow(orderId);

        if (!Objects.equals(order.getDriverId(), driverId)) {
            throw new BusinessException("无权操作该订单");
        }
        if (!Objects.equals(order.getOrderStatus(), OrderStatusEnum.IN_PROGRESS.getCode())) {
            throw new BusinessException("只有行程中的订单才能结束");
        }

        BigDecimal realDistance = (dto != null && dto.getRealDistance() != null)
                ? dto.getRealDistance().setScale(3, RoundingMode.HALF_UP)
                : order.getEstDistance();
        BigDecimal realPrice = calcEstimatePrice(realDistance, order.getVehicleType(), order.getIsExpedited());

        LocalDateTime now = LocalDateTime.now();
        int updated = rideOrderMapper.update(null, new LambdaUpdateWrapper<RideOrder>()
                .eq(RideOrder::getOrderId, orderId)
                .eq(RideOrder::getDriverId, driverId)
                .eq(RideOrder::getOrderStatus, OrderStatusEnum.IN_PROGRESS.getCode())
                .set(RideOrder::getOrderStatus, OrderStatusEnum.WAIT_PAY.getCode())
                .set(RideOrder::getFinishTime, now)
                .set(RideOrder::getRealDistance, realDistance)
                .set(RideOrder::getRealPrice, realPrice)
        );
        if (updated == 0) {
            throw new BusinessException("订单状态已变更，操作失败");
        }

        redisCacheHelper.evictWithDoubleDelete(RedisConstants.ORDER_DETAIL_CACHE_PREFIX + orderId);
        return toVO(getByOrderIdOrThrow(orderId));
    }

    @Override
    public OrderVO payOrder(Long orderId) {
        Long currentUserId = requireCurrentUserId();
        RideOrder order = getByOrderIdOrThrow(orderId);

        if (!Objects.equals(order.getUserId(), currentUserId)) {
            throw new BusinessException("只能支付自己发起的订单");
        }
        if (!Objects.equals(order.getOrderStatus(), OrderStatusEnum.WAIT_PAY.getCode())) {
            throw new BusinessException("当前订单状态不是待支付");
        }

        LocalDateTime now = LocalDateTime.now();
        int updated = rideOrderMapper.update(null, new LambdaUpdateWrapper<RideOrder>()
                .eq(RideOrder::getOrderId, orderId)
                .eq(RideOrder::getUserId, currentUserId)
                .eq(RideOrder::getOrderStatus, OrderStatusEnum.WAIT_PAY.getCode())
                .set(RideOrder::getOrderStatus, OrderStatusEnum.PAID.getCode())
                .set(RideOrder::getPayTime, now)
        );
        if (updated == 0) {
            throw new BusinessException("订单状态已变更，支付失败");
        }

        redisCacheHelper.evictWithDoubleDelete(RedisConstants.ORDER_DETAIL_CACHE_PREFIX + orderId);
        return toVO(getByOrderIdOrThrow(orderId));
    }

    // ==================== 私有辅助方法 ====================

    private Long requireCurrentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BusinessException("未获取到当前登录用户信息");
        }
        return userId;
    }

    private RideOrder getByOrderIdOrThrow(Long orderId) {
        RideOrder order = rideOrderMapper.selectOne(
                new LambdaQueryWrapper<RideOrder>().eq(RideOrder::getOrderId, orderId)
        );
        if (order == null) {
            throw new BusinessException("订单不存在: " + orderId);
        }
        return order;
    }

    private OrderVO toVO(RideOrder order) {
        OrderVO vo = new OrderVO();
        BeanUtils.copyProperties(order, vo);
        String desc = Arrays.stream(OrderStatusEnum.values())
                .filter(e -> Objects.equals(e.getCode(), order.getOrderStatus()))
                .map(OrderStatusEnum::getDesc)
                .findFirst()
                .orElse("未知状态");
        vo.setOrderStatusDesc(desc);
        return vo;
    }

    /**
     * Haversine 公式估算两点球面距离（实际道路通常乘 1.25 绕路系数）
     */
    private BigDecimal calcDistanceKm(double lat1, double lng1, double lat2, double lng2) {
        final double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        double roadKm = earthRadiusKm * c * 1.25;
        return BigDecimal.valueOf(Math.max(roadKm, 0.5)).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 简单预估一口价：起步价(3km内) + 里程费 + 加急费
     */
    private BigDecimal calcEstimatePrice(BigDecimal distanceKm, Integer vehicleType, Integer isExpedited) {
        int type = vehicleType == null ? 1 : vehicleType;
        BigDecimal basePrice = switch (type) {
            case 2 -> BigDecimal.valueOf(15); // 优享
            case 3 -> BigDecimal.valueOf(22); // 专车
            default -> BigDecimal.valueOf(10); // 快车
        };
        BigDecimal perKm = switch (type) {
            case 2 -> BigDecimal.valueOf(3.2);
            case 3 -> BigDecimal.valueOf(4.5);
            default -> BigDecimal.valueOf(2.4);
        };
        BigDecimal extraKm = distanceKm.subtract(BigDecimal.valueOf(3)).max(BigDecimal.ZERO);
        BigDecimal total = basePrice.add(extraKm.multiply(perKm));
        if (Objects.equals(isExpedited, 1)) {
            total = total.add(BigDecimal.valueOf(5));
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }
}
