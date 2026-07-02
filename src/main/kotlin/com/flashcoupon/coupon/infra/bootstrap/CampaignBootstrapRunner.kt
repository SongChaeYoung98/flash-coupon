package com.flashcoupon.coupon.infra.bootstrap

import com.flashcoupon.coupon.domain.CouponCampaign
import com.flashcoupon.coupon.domain.CouponCampaignRepository
import com.flashcoupon.coupon.domain.CouponInventory
import com.flashcoupon.coupon.domain.CouponInventoryRepository
import org.springframework.boot.CommandLineRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Instant
import java.time.temporal.ChronoUnit

@Configuration
class CampaignBootstrapRunner {
    @Bean
    fun seedCampaign(
        campaignRepository: CouponCampaignRepository,
        inventoryRepository: CouponInventoryRepository,
    ): CommandLineRunner = CommandLineRunner {
        if (campaignRepository.count() > 0) {
            return@CommandLineRunner
        }

        val campaign = campaignRepository.save(
            CouponCampaign(
                code = "FLASH-100",
                name = "Flash coupon 100 users",
                startsAt = Instant.now().minus(1, ChronoUnit.HOURS),
                endsAt = Instant.now().plus(1, ChronoUnit.DAYS),
                totalQuantity = 100,
            ),
        )
        inventoryRepository.save(CouponInventory(campaignId = campaign.id, remainingQuantity = 100))
    }
}
