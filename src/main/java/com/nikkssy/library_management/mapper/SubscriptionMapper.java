
package com.nikkssy.library_management.mapper;

import com.nikkssy.library_management.dto.subscriptions.request.CreateSubscriptionRequest;
import com.nikkssy.library_management.dto.subscriptions.response.SubscriptionResponse;
import com.nikkssy.library_management.entity.Subscription;
import com.nikkssy.library_management.entity.SubscriptionPlan;
import com.nikkssy.library_management.entity.Users;

import org.springframework.stereotype.Component;

@Component
public class SubscriptionMapper {

    public Subscription toEntity(
            CreateSubscriptionRequest request,
            Users user,
            SubscriptionPlan plan
    ) {

        Subscription subscription = new Subscription();

        subscription.setUser(user);
        subscription.setPlan(plan);
        subscription.setNotes(request.notes());

        subscription.initializeFromPlan();

        return subscription;
    }

    public SubscriptionResponse toResponse(
            Subscription subscription
    ) {

        return new SubscriptionResponse(

                subscription.getId(),

                subscription.getUser().getId(),
                subscription.getPlan().getId(),

                subscription.getPlanName(),
                subscription.getPlanCode(),

                subscription.getDurationDays(),

                subscription.getPrice(),
                subscription.getCurrency(),

                subscription.getPaymentStatus(),

                subscription.getMaxBooksAllowed(),
                subscription.getMaxDaysPerBook(),

                subscription.isActive(),
                subscription.isAutoRenew(),

                subscription.isValid(),
                subscription.isExpired(),

                subscription.getStartTime(),
                subscription.getEndTime(),
                subscription.getCancelledAt(),

                subscription.getDaysRemaining(),

                subscription.getCancellationReason(),
                subscription.getNotes(),

                subscription.getCreatedAt(),
                subscription.getUpdatedAt(),

                subscription.getCreatedBy(),
                subscription.getUpdatedBy()
        );
    }
}
