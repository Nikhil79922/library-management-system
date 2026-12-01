
package com.nikkssy.library_management.mapper;

import com.nikkssy.library_management.dto.subscriptionPlan.request.CreateSubscriptionPlanRequest;
import com.nikkssy.library_management.dto.subscriptionPlan.request.UpdateSubscriptionPlanRequest;
import com.nikkssy.library_management.dto.subscriptionPlan.response.SubscriptionPlanResponse;
import com.nikkssy.library_management.entity.SubscriptionPlan;
import org.springframework.stereotype.Component;

@Component
public class SubscriptionPlanMapper {

    public SubscriptionPlan toEntity(
            CreateSubscriptionPlanRequest request
    ) {
        SubscriptionPlan plan = new SubscriptionPlan();

        plan.setPlanCode(request.planCode());
        plan.setName(request.name());
        plan.setDescription(request.description());
        plan.setDurationDays(request.durationDays());
        plan.setPrice(request.price());
        plan.setCurrency(request.currency());
        plan.setMaxBooksAllowed(request.maxBooksAllowed());
        plan.setMaxDaysPerBook(request.maxDaysPerBook());

        plan.setDisplayOrder(
                request.displayOrder() != null
                        ? request.displayOrder()
                        : 0
        );

        plan.setActive(
                request.active() != null
                        ? request.active()
                        : true
        );

        plan.setFeatured(
                request.featured() != null
                        ? request.featured()
                        : false
        );

        plan.setBadgeText(request.badgeText());
        plan.setAdminNotes(request.adminNotes());

        return plan;
    }

    public SubscriptionPlanResponse toResponse(SubscriptionPlan plan) {
        return new SubscriptionPlanResponse(
                plan.getId(),
                plan.getPlanCode(),
                plan.getName(),
                plan.getDescription(),
                plan.getDurationDays(),
                plan.getPrice(),
                plan.getCurrency(),
                plan.getMaxBooksAllowed(),
                plan.getMaxDaysPerBook(),
                plan.getDisplayOrder(),
                plan.isActive(),
                plan.isFeatured(),
                plan.getBadgeText(),
                plan.getCreatedAt(),
                plan.getUpdatedAt(),
                plan.getCreatedBy(),
                plan.getUpdatedBy()
        );
    }

    public void updateEntity(
            UpdateSubscriptionPlanRequest request,
            SubscriptionPlan plan
    ) {
        plan.setPlanCode(request.planCode());
        plan.setName(request.name());
        plan.setDescription(request.description());
        plan.setDurationDays(request.durationDays());
        plan.setPrice(request.price());
        plan.setCurrency(request.currency());
        plan.setMaxBooksAllowed(request.maxBooksAllowed());
        plan.setMaxDaysPerBook(request.maxDaysPerBook());
        plan.setDisplayOrder(request.displayOrder());
        plan.setActive(request.active());
        plan.setFeatured(request.featured());
        plan.setBadgeText(request.badgeText());
        plan.setAdminNotes(request.adminNotes());
    }
}
