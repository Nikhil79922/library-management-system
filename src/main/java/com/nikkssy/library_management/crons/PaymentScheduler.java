package com.nikkssy.library_management.crons;

import com.nikkssy.library_management.services.impl.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentScheduler {

    private final PaymentService paymentService;

    @Scheduled(fixedDelay = 60_000)
    public void cancelStalePayments() {
        int cancelledCount = paymentService.cancelStalePayments();

        if (cancelledCount > 0) {
            log.info("Cancelled {} stale payments", cancelledCount);
        }
    }
}