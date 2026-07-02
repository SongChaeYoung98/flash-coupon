package com.flashcoupon.coupon.application.port

import com.flashcoupon.coupon.application.CouponIssueCommand

fun interface CouponIssuePublisher {
    fun publish(command: CouponIssueCommand)
}
