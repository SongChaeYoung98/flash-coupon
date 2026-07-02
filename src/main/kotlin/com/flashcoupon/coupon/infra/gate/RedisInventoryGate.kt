package com.flashcoupon.coupon.infra.gate

import com.flashcoupon.coupon.application.port.InventoryGate
import com.flashcoupon.coupon.domain.CouponInventoryRepository
import org.springframework.data.redis.core.StringRedisTemplate

class RedisInventoryGate(
    private val redisTemplate: StringRedisTemplate,
    private val inventoryRepository: CouponInventoryRepository,
) : InventoryGate {
    override fun tryEnter(campaignId: Long, userId: String): Boolean {
        val key = key(campaignId)
        initializeIfAbsent(key, campaignId)

        val remaining = redisTemplate.opsForValue().decrement(key) ?: return false
        if (remaining < 0) {
            redisTemplate.opsForValue().increment(key)
            return false
        }
        return true
    }

    private fun initializeIfAbsent(key: String, campaignId: Long) {
        if (redisTemplate.hasKey(key)) {
            return
        }

        val remaining = inventoryRepository.findById(campaignId)
            .map { it.remainingQuantity.toString() }
            .orElse("0")
        redisTemplate.opsForValue().setIfAbsent(key, remaining)
    }

    private fun key(campaignId: Long): String = "coupon:campaign:$campaignId:remaining"
}
