package com.flashcoupon.coupon.infra.config

import com.flashcoupon.coupon.application.CouponIssueCommand
import com.flashcoupon.coupon.application.CouponIssueProperties
import com.flashcoupon.coupon.application.port.CouponIssueProcessor
import com.flashcoupon.coupon.application.port.CouponIssuePublisher
import com.flashcoupon.coupon.application.port.InventoryGate
import com.flashcoupon.coupon.application.port.IssueLockManager
import com.flashcoupon.coupon.domain.CouponInventoryRepository
import com.flashcoupon.coupon.domain.InventoryGateType
import com.flashcoupon.coupon.domain.LockType
import com.flashcoupon.coupon.infra.gate.NoopInventoryGate
import com.flashcoupon.coupon.infra.gate.RedisInventoryGate
import com.flashcoupon.coupon.infra.lock.LocalIssueLockManager
import com.flashcoupon.coupon.infra.lock.RedissonIssueLockManager
import com.flashcoupon.coupon.infra.messaging.KafkaCouponIssuePublisher
import com.flashcoupon.coupon.infra.messaging.NoopCouponIssuePublisher
import org.redisson.Redisson
import org.redisson.api.RedissonClient
import org.redisson.config.Config
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.autoconfigure.data.redis.RedisProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.kafka.core.KafkaTemplate

@Configuration
class CouponStrategyConfig {
    @Bean
    fun inventoryGate(
        properties: CouponIssueProperties,
        redisTemplate: StringRedisTemplate,
        inventoryRepository: CouponInventoryRepository,
    ): InventoryGate = when (properties.inventoryGateType) {
        InventoryGateType.NONE -> NoopInventoryGate()
        InventoryGateType.REDIS_DECR -> RedisInventoryGate(redisTemplate, inventoryRepository)
    }

    @Bean
    @ConditionalOnProperty(prefix = "coupon.issue", name = ["lock-type"], havingValue = "REDISSON")
    fun redissonClient(redisProperties: RedisProperties): RedissonClient {
        val config = Config()
        config.useSingleServer().address = "redis://${redisProperties.host}:${redisProperties.port}"
        return Redisson.create(config)
    }

    @Bean
    fun issueLockManager(
        properties: CouponIssueProperties,
        redissonClientProvider: ObjectProvider<RedissonClient>,
    ): IssueLockManager = when (properties.lockType) {
        LockType.LOCAL -> LocalIssueLockManager()
        LockType.REDISSON -> RedissonIssueLockManager(redissonClientProvider.getObject())
    }

    @Bean
    fun couponIssuePublisher(
        properties: CouponIssueProperties,
        processor: CouponIssueProcessor,
        kafkaTemplate: KafkaTemplate<String, CouponIssueCommand>,
    ): CouponIssuePublisher =
        if (properties.strategy.name == "ASYNC_QUEUE") {
            KafkaCouponIssuePublisher(kafkaTemplate, properties)
        } else {
            NoopCouponIssuePublisher(processor)
        }
}
