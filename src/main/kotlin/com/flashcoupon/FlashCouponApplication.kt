package com.flashcoupon

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class FlashCouponApplication

fun main(args: Array<String>) {
    runApplication<FlashCouponApplication>(*args)
}
