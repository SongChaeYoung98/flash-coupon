package com.flashcoupon.coupon.api

import com.flashcoupon.coupon.application.CouponIssueException
import com.flashcoupon.coupon.application.DuplicateIssueException
import com.flashcoupon.coupon.application.InvalidCouponStateException
import com.flashcoupon.coupon.application.NotFoundException
import com.flashcoupon.coupon.application.SoldOutException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(DuplicateIssueException::class)
    fun handleDuplicate(ex: DuplicateIssueException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.CONFLICT).body(mapOf("message" to ex.message.orEmpty()))

    @ExceptionHandler(SoldOutException::class)
    fun handleSoldOut(ex: SoldOutException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.GONE).body(mapOf("message" to ex.message.orEmpty()))

    @ExceptionHandler(InvalidCouponStateException::class)
    fun handleState(ex: InvalidCouponStateException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.BAD_REQUEST).body(mapOf("message" to ex.message.orEmpty()))

    @ExceptionHandler(NotFoundException::class)
    fun handleNotFound(ex: NotFoundException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.NOT_FOUND).body(mapOf("message" to ex.message.orEmpty()))

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(ex: MethodArgumentNotValidException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.BAD_REQUEST).body(mapOf("message" to "invalid request"))

    @ExceptionHandler(CouponIssueException::class)
    fun handleGeneric(ex: CouponIssueException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(mapOf("message" to ex.message.orEmpty()))
}
