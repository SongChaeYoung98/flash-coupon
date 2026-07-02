package com.flashcoupon.coupon.application

import com.flashcoupon.coupon.domain.IssueStatus

data class CouponIssueResult(
    val campaignId: Long,
    val userId: String,
    val status: IssueStatus,
    val message: String,
)
