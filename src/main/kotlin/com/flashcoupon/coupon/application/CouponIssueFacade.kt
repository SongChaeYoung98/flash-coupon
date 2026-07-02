package com.flashcoupon.coupon.application

import com.flashcoupon.coupon.application.port.CouponIssueProcessor
import com.flashcoupon.coupon.application.port.CouponIssuePublisher
import com.flashcoupon.coupon.application.port.InventoryGate
import com.flashcoupon.coupon.application.port.IssueLockManager
import com.flashcoupon.coupon.domain.IssueMode
import com.flashcoupon.coupon.domain.IssueStatus
import org.springframework.stereotype.Service

@Service
class CouponIssueFacade(
    private val properties: CouponIssueProperties,
    private val inventoryGate: InventoryGate,
    private val lockManager: IssueLockManager,
    private val processor: CouponIssueProcessor,
    private val publisher: CouponIssuePublisher,
) {
    fun issue(command: CouponIssueCommand): CouponIssueResult {
        if (!inventoryGate.tryEnter(command.campaignId, command.userId)) {
            throw SoldOutException("inventory gate rejected request")
        }

        return lockManager.execute("coupon:${command.campaignId}:user:${command.userId}") {
            when (properties.strategy) {
                IssueMode.SYNC_RDB -> processor.process(command)
                IssueMode.ASYNC_QUEUE -> {
                    publisher.publish(command)
                    CouponIssueResult(
                        campaignId = command.campaignId,
                        userId = command.userId,
                        status = IssueStatus.ACCEPTED,
                        message = "request accepted",
                    )
                }
            }
        }
    }
}
