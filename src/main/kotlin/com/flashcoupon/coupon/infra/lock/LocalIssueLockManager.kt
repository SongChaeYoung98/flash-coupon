package com.flashcoupon.coupon.infra.lock

import com.flashcoupon.coupon.application.port.IssueLockManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class LocalIssueLockManager : IssueLockManager {
    private val locks = ConcurrentHashMap<String, ReentrantLock>()

    override fun <T> execute(key: String, action: () -> T): T {
        val lock = locks.computeIfAbsent(key) { ReentrantLock() }
        return lock.withLock(action)
    }
}
