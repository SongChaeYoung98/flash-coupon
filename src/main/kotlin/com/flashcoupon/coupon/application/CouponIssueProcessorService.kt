package com.flashcoupon.coupon.application

import com.flashcoupon.coupon.application.port.CouponIssueProcessor
import com.flashcoupon.coupon.domain.CouponCampaignRepository
import com.flashcoupon.coupon.domain.CouponInventoryRepository
import com.flashcoupon.coupon.domain.CouponIssuance
import com.flashcoupon.coupon.domain.CouponIssuanceRepository
import com.flashcoupon.coupon.domain.IssueStatus
import jakarta.transaction.Transactional
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Instant

@Service
class CouponIssueProcessorService(
    private val campaignRepository: CouponCampaignRepository,
    private val inventoryRepository: CouponInventoryRepository,
    private val issuanceRepository: CouponIssuanceRepository,
    private val clock: Clock,
) : CouponIssueProcessor {
    @Transactional
    override fun process(command: CouponIssueCommand): CouponIssueResult {
        val now = Instant.now(clock)
        val campaign = campaignRepository.findById(command.campaignId)
            .orElseThrow { NotFoundException("campaign not found") }

        if (!campaign.isIssuable(now)) {
            throw InvalidCouponStateException("campaign is not open")
        }

        if (issuanceRepository.existsByCampaignIdAndUserId(command.campaignId, command.userId)) {
            throw DuplicateIssueException("coupon already issued for user")
        }

        val inventory = inventoryRepository.findByCampaignIdForUpdate(command.campaignId)
            .orElseThrow { NotFoundException("inventory not found") }

        if (inventory.remainingQuantity <= 0) {
            throw SoldOutException("coupon sold out")
        }

        inventory.decrease()
        inventoryRepository.save(inventory)

        try {
            issuanceRepository.save(CouponIssuance.of(command.campaignId, command.userId, now))
        } catch (ex: DataIntegrityViolationException) {
            throw DuplicateIssueException("coupon already issued for user")
        }

        return CouponIssueResult(
            campaignId = command.campaignId,
            userId = command.userId,
            status = IssueStatus.ISSUED,
            message = "coupon issued",
        )
    }
}
