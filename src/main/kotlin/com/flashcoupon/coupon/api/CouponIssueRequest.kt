package com.flashcoupon.coupon.api

import jakarta.validation.constraints.NotBlank

data class CouponIssueRequest(
    @field:NotBlank
    val userId: String,
)
