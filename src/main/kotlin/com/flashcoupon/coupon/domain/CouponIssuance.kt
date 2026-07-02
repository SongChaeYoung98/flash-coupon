package com.flashcoupon.coupon.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant

@Entity
@Table(
    name = "coupon_issuance",
    uniqueConstraints = [UniqueConstraint(name = "uk_coupon_campaign_user", columnNames = ["campaign_id", "user_id"])],
)
class CouponIssuance(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(name = "campaign_id", nullable = false)
    val campaignId: Long,
    @Column(name = "user_id", nullable = false, length = 100)
    val userId: String,
    @Column(name = "issued_at", nullable = false)
    val issuedAt: Instant,
) {
    companion object {
        fun of(campaignId: Long, userId: String, issuedAt: Instant): CouponIssuance =
            CouponIssuance(campaignId = campaignId, userId = userId, issuedAt = issuedAt)
    }
}
