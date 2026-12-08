-- KEYS[1]: 分布式锁 Key
-- ARGV[1]: 当前线程持有的锁标识 (UUID)
if redis.call('GET', KEYS[1]) == ARGV[1] then
    return redis.call('DEL', KEYS[1])
end
return 0
