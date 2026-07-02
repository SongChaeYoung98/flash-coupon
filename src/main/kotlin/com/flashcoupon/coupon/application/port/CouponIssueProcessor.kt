package com.flashcoupon.coupon.application.port

import com.flashcoupon.coupon.application.CouponIssueCommand
import com.flashcoupon.coupon.application.CouponIssueResult

fun interface CouponIssueProcessor {
    fun process(command: CouponIssueCommand): CouponIssueResult
}
