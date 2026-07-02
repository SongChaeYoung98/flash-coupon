package com.flashcoupon.coupon.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "coupon_campaign")
class CouponCampaign(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(name = "code", nullable = false, unique = true, length = 100)
    val code: String,
    @Column(name = "name", nullable = false)
    val name: String,
    @Column(name = "starts_at", nullable = false)
    val startsAt: Instant,
    @Column(name = "ends_at", nullable = false)
    val endsAt: Instant,
    @Column(name = "total_quantity", nullable = false)
    val totalQuantity: Long,
) {
    fun isIssuable(now: Instant): Boolean = !now.isBefore(startsAt) && now.isBefore(endsAt)
}
