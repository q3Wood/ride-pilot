package com.ridepilot.backend.common;

/**
 * 全局 Redis Key 前缀与过期时间常量池
 */
public final class RedisConstants {

    private RedisConstants() {
    }

    // ================= 1. 司机定位与派单模块 =================
    /** 司机实时经纬度 GEO 池 Key */
    public static final String DRIVER_GEO_KEY = "rp:driver:geo";
    /** 司机活跃心跳前缀 -> rp:driver:hb:{driverId} */
    public static final String DRIVER_HEARTBEAT_PREFIX = "rp:driver:hb:";
    /** 司机心跳过期时间（秒） */
    public static final long DRIVER_HEARTBEAT_TTL_SECONDS = 60L;

    // ================= 2. 订单抢单与延迟队列模块（Phase 2.2~2.3 预留） =================
    /** 待抢订单池 Hash/String 前缀 -> rp:order:pool:{orderId} */
    public static final String ORDER_POOL_PREFIX = "rp:order:pool:";
    /** 待抢订单 ID 集合 Set Key */
    public static final String ORDER_POOL_IDS_KEY = "rp:order:pool:ids";
    /** 待抢订单在 Redis 中的过期时间（秒，30分钟） */
    public static final long ORDER_POOL_TTL_SECONDS = 1800L;
    /** 订单超时自动取消 ZSet 延迟队列 Key */
    public static final String ORDER_DELAY_CANCEL_KEY = "rp:order:delay:cancel";
    /** 订单待接单超时时间（秒，调试期设60秒，生产可设300~900秒） */
    public static final long ORDER_WAIT_TIMEOUT_SECONDS = 60L;

    /** 订单详情缓存前缀 -> rp:order:detail:{orderId} */
    public static final String ORDER_DETAIL_CACHE_PREFIX = "rp:order:detail:";
    /** 订单详情缓存基础过期时间（秒） */
    public static final long ORDER_DETAIL_TTL_SECONDS = 300L;

    /** 缓存空值占位符（防穿透） */
    public static final String CACHE_NULL_VALUE = "NULL";
    /** 空值缓存过期时间（秒） */
    public static final long ORDER_NULL_TTL_SECONDS = 120L;

    /** 订单详情重建分布式锁前缀 -> rp:lock:order:detail:{orderId} */
    public static final String ORDER_DETAIL_LOCK_PREFIX = "rp:lock:order:detail:";

    // ================= 3. 用户认证模块（Phase 4 预留） =================
    /** 登录 Token 缓存前缀 -> rp:login:token:{userId} */
    public static final String LOGIN_TOKEN_PREFIX = "rp:login:token:";
    /** 登录 Token 过期时间（天） */
    public static final long LOGIN_TOKEN_TTL_DAYS = 7L;
}
