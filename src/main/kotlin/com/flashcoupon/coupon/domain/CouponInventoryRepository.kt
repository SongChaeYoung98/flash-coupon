package com.flashcoupon.coupon.domain

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.Optional

interface CouponInventoryRepository : JpaRepository<CouponInventory, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ci from CouponInventory ci where ci.campaignId = :campaignId")
    fun findByCampaignIdForUpdate(@Param("campaignId") campaignId: Long): Optional<CouponInventory>
}
