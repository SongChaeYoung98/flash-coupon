package com.flashcoupon.coupon.infra.lock

import com.flashcoupon.coupon.application.port.IssueLockManager
import org.redisson.api.RedissonClient
import java.util.concurrent.TimeUnit

class RedissonIssueLockManager(
    private val redissonClient: RedissonClient,
) : IssueLockManager {
    override fun <T> execute(key: String, action: () -> T): T {
        val lock = redissonClient.getLock(key)
        val acquired = lock.tryLock(3, 5, TimeUnit.SECONDS)
        require(acquired) { "failed to acquire distributed lock" }
        return try {
            action()
        } finally {
            if (lock.isHeldByCurrentThread) {
                lock.unlock()
            }
        }
    }
}
