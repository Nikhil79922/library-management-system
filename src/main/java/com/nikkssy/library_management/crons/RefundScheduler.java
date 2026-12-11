package com.nikkssy.library_management.crons;

import com.nikkssy.library_management.services.impl.RefundService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class RefundScheduler {

    private final RefundService refundService;

    /** Sends queued refunds to the gateways. */
    @Scheduled(fixedDelay = 60_000)
    public void processPendingRefunds() {

        int count = refundService.processPendingRefunds();

        if (count > 0) {
            log.info("Completed {} refunds", count);
        }
    }

    /** Asks the gateways about refunds they accepted but hadn't finished. Banks take hours or days. */
    @Scheduled(initialDelay = 300_000, fixedDelay = 3_600_000)
    public void checkSentRefunds() {

        int count = refundService.checkSentRefunds();

        if (count > 0) {
            log.info("{} refunds have reached the member", count);
        }
    }
}
