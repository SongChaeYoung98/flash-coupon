package com.flashcoupon.coupon.api

import com.flashcoupon.coupon.application.CouponIssueCommand
import com.flashcoupon.coupon.application.CouponIssueFacade
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/campaigns")
class CouponIssueController(
    private val couponIssueFacade: CouponIssueFacade,
) {
    @PostMapping("/{campaignId}/issue")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun issue(
        @PathVariable campaignId: Long,
        @Valid @RequestBody request: CouponIssueRequest,
    ): CouponIssueResponse {
        val result = couponIssueFacade.issue(CouponIssueCommand(campaignId, request.userId))
        return CouponIssueResponse.from(result)
    }
}
