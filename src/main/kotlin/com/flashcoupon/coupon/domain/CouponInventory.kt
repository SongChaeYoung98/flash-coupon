package com.flashcoupon.coupon.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.Version

@Entity
@Table(name = "coupon_inventory")
class CouponInventory(
    @Id
    @Column(name = "campaign_id")
    val campaignId: Long,
    @Column(name = "remaining_quantity", nullable = false)
    var remainingQuantity: Long,
    @Version
    @Column(name = "version")
    var version: Long? = null,
) {
    fun decrease() {
        require(remainingQuantity > 0) { "inventory exhausted" }
        remainingQuantity -= 1
    }
}
