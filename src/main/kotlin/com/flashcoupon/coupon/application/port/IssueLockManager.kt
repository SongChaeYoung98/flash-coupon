package com.flashcoupon.coupon.application.port

interface IssueLockManager {
    fun <T> execute(key: String, action: () -> T): T
}
