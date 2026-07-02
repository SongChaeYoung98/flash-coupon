package com.flashcoupon.coupon.application

import com.flashcoupon.coupon.domain.InventoryGateType
import com.flashcoupon.coupon.domain.IssueMode
import com.flashcoupon.coupon.domain.LockType
import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "coupon.issue")
data class CouponIssueProperties(
    val strategy: IssueMode = IssueMode.SYNC_RDB,
    val lockType: LockType = LockType.LOCAL,
    val inventoryGateType: InventoryGateType = InventoryGateType.NONE,
    val topic: String = "coupon-issue-requests",
)
