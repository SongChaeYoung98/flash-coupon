package com.flashcoupon.coupon.infra.gate

import com.flashcoupon.coupon.application.port.InventoryGate

class NoopInventoryGate : InventoryGate {
    override fun tryEnter(campaignId: Long, userId: String): Boolean = true
}
