package com.flashcoupon.coupon.application

data class CouponIssueCommand(
    val campaignId: Long,
    val userId: String,
)
