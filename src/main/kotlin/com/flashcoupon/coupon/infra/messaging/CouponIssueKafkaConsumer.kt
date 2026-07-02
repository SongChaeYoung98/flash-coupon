package com.flashcoupon.coupon.infra.messaging

import com.flashcoupon.coupon.application.CouponIssueCommand
import com.flashcoupon.coupon.application.CouponIssueProcessorService
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component

@Component
@ConditionalOnProperty(prefix = "coupon.issue", name = ["strategy"], havingValue = "ASYNC_QUEUE")
class CouponIssueKafkaConsumer(
    private val processorService: CouponIssueProcessorService,
) {
    @KafkaListener(topics = ["\${coupon.issue.topic}"], groupId = "\${spring.kafka.consumer.group-id}")
    fun consume(command: CouponIssueCommand) {
        processorService.process(command)
    }
}
