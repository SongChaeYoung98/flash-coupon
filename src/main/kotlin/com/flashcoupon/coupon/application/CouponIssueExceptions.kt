package com.flashcoupon.coupon.application

open class CouponIssueException(message: String) : RuntimeException(message)

class DuplicateIssueException(message: String) : CouponIssueException(message)

class SoldOutException(message: String) : CouponIssueException(message)

class InvalidCouponStateException(message: String) : CouponIssueException(message)

class NotFoundException(message: String) : CouponIssueException(message)
