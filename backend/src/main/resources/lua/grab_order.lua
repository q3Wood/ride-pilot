-- KEYS[1]: 订单抢单信息 Hash Key (rp:order:pool:{orderId})
-- KEYS[2]: 待抢订单 ID 集合 Set Key (rp:order:pool:ids)
-- ARGV[1]: 抢单司机 ID
-- ARGV[2]: 订单 ID

-- 1. 订单不在池中（已过期或被取消）
if redis.call('EXISTS', KEYS[1]) == 0 then
    return -1
end

-- 2. 校验订单当前是否仍为待接单状态 (10)
local status = redis.call('HGET', KEYS[1], 'status')
if status ~= '10' then
    return 0
end

-- 3. 防止乘客自己抢自己的单
local passengerId = redis.call('HGET', KEYS[1], 'userId')
if passengerId == ARGV[1] then
    return -2
end

-- 4. 原子抢单：状态改为 20，记录司机 ID，从待抢集合移除
redis.call('HSET', KEYS[1], 'status', '20', 'driverId', ARGV[1])
redis.call('SREM', KEYS[2], ARGV[2])
return 1
