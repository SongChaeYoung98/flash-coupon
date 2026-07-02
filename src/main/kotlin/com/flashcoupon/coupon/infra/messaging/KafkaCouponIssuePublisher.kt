package com.flashcoupon.coupon.infra.messaging

import com.flashcoupon.coupon.application.CouponIssueCommand
import com.flashcoupon.coupon.application.CouponIssueProperties
import com.flashcoupon.coupon.application.port.CouponIssuePublisher
import org.springframework.kafka.core.KafkaTemplate

class KafkaCouponIssuePublisher(
    private val kafkaTemplate: KafkaTemplate<String, CouponIssueCommand>,
    private val properties: CouponIssueProperties,
) : CouponIssuePublisher {
    override fun publish(command: CouponIssueCommand) {
        kafkaTemplate.send(properties.topic, command.userId, command)
    }
}
