package com.flashcoupon.coupon.infra.messaging

import com.flashcoupon.coupon.application.CouponIssueCommand
import com.flashcoupon.coupon.application.port.CouponIssueProcessor
import com.flashcoupon.coupon.application.port.CouponIssuePublisher

class NoopCouponIssuePublisher(
    private val processor: CouponIssueProcessor,
) : CouponIssuePublisher {
    override fun publish(command: CouponIssueCommand) {
        processor.process(command)
    }
}
