package com.flashcoupon.coupon.domain

import org.springframework.data.jpa.repository.JpaRepository

interface CouponCampaignRepository : JpaRepository<CouponCampaign, Long>
