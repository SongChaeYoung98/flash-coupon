package com.flashcoupon.coupon.domain

import org.springframework.data.jpa.repository.JpaRepository

interface CouponIssuanceRepository : JpaRepository<CouponIssuance, Long> {
    fun existsByCampaignIdAndUserId(campaignId: Long, userId: String): Boolean
    fun countByCampaignId(campaignId: Long): Long
}
