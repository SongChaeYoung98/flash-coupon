package com.flashcoupon.coupon.application.port

fun interface InventoryGate {
    fun tryEnter(campaignId: Long, userId: String): Boolean
}
