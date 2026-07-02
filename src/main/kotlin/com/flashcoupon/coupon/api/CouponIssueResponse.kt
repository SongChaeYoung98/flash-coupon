package com.flashcoupon.coupon.api

import com.flashcoupon.coupon.application.CouponIssueResult

data class CouponIssueResponse(
    val campaignId: Long,
    val userId: String,
    val status: String,
    val message: String,
) {
    companion object {
        fun from(result: CouponIssueResult): CouponIssueResponse =
            CouponIssueResponse(
                campaignId = result.campaignId,
                userId = result.userId,
                status = result.status.name,
                message = result.message,
            )
    }
}
