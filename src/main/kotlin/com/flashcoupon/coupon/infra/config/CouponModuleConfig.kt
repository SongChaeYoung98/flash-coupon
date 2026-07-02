package com.flashcoupon.coupon.infra.config

import com.flashcoupon.coupon.application.CouponIssueProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@Configuration
@EnableConfigurationProperties(CouponIssueProperties::class)
class CouponModuleConfig {
    @Bean
    fun clock(): Clock = Clock.systemUTC()
}
