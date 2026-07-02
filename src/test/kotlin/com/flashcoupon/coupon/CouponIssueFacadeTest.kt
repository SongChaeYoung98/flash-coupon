package com.flashcoupon.coupon

import com.flashcoupon.coupon.application.CouponIssueCommand
import com.flashcoupon.coupon.application.CouponIssueFacade
import com.flashcoupon.coupon.application.DuplicateIssueException
import com.flashcoupon.coupon.application.SoldOutException
import com.flashcoupon.coupon.domain.CouponCampaign
import com.flashcoupon.coupon.domain.CouponCampaignRepository
import com.flashcoupon.coupon.domain.CouponInventory
import com.flashcoupon.coupon.domain.CouponInventoryRepository
import com.flashcoupon.coupon.domain.CouponIssuanceRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@SpringBootTest
class CouponIssueFacadeTest {
    @Autowired
    private lateinit var couponIssueFacade: CouponIssueFacade

    @Autowired
    private lateinit var campaignRepository: CouponCampaignRepository

    @Autowired
    private lateinit var inventoryRepository: CouponInventoryRepository

    @Autowired
    private lateinit var issuanceRepository: CouponIssuanceRepository

    private var campaignId: Long = 0

    @BeforeEach
    fun setUp() {
        issuanceRepository.deleteAll()
        inventoryRepository.deleteAll()
        campaignRepository.deleteAll()

        val campaign = campaignRepository.save(
            CouponCampaign(
                code = "TEST-100",
                name = "test campaign",
                startsAt = Instant.now().minus(10, ChronoUnit.MINUTES),
                endsAt = Instant.now().plus(10, ChronoUnit.MINUTES),
                totalQuantity = 100,
            ),
        )
        inventoryRepository.save(CouponInventory(campaignId = campaign.id, remainingQuantity = 100))
        campaignId = campaign.id
    }

    @Test
    fun `same user cannot receive coupon twice`() {
        couponIssueFacade.issue(CouponIssueCommand(campaignId, "user-1"))

        assertThrows(DuplicateIssueException::class.java) {
            couponIssueFacade.issue(CouponIssueCommand(campaignId, "user-1"))
        }
    }

    @Test
    fun `at most 100 users receive coupon under concurrency`() {
        val executor = Executors.newFixedThreadPool(32)
        val latch = CountDownLatch(200)
        val success = AtomicInteger(0)
        val soldOut = AtomicInteger(0)
        val failures = ConcurrentLinkedQueue<Throwable>()

        repeat(200) { index ->
            executor.submit {
                try {
                    couponIssueFacade.issue(CouponIssueCommand(campaignId, "user-$index"))
                    success.incrementAndGet()
                } catch (_: SoldOutException) {
                    soldOut.incrementAndGet()
                } catch (ex: Throwable) {
                    failures.add(ex)
                } finally {
                    latch.countDown()
                }
            }
        }

        latch.await(10, TimeUnit.SECONDS)
        executor.shutdown()

        assertEquals(100, success.get())
        assertEquals(100, soldOut.get())
        assertEquals(0, failures.size)
        assertEquals(100, issuanceRepository.countByCampaignId(campaignId))
    }
}
