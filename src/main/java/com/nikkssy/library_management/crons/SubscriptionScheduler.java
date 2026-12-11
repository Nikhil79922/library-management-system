package com.nikkssy.library_management.crons;

import com.nikkssy.library_management.services.impl.SubscriptionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SubscriptionScheduler {

    private final SubscriptionService subscriptionService;

    @Scheduled(fixedDelay = 30_000)
    public void deactivateExpiredSubscriptions() {
        int updatedCount = subscriptionService.deActivateExpiredSubscription();

        if (updatedCount > 0) {
            log.info("Deactivated {} expired subscriptions", updatedCount);
        }
    }

}
