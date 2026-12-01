package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.subscriptionPlan.request.CreateSubscriptionPlanRequest;
import com.nikkssy.library_management.dto.subscriptionPlan.request.UpdateSubscriptionPlanRequest;
import com.nikkssy.library_management.dto.subscriptionPlan.response.SubscriptionPlanResponse;
import org.springframework.data.domain.Pageable;

public interface SubscriptionPlanService {

    SubscriptionPlanResponse
           createSubscriptionPlan(CreateSubscriptionPlanRequest subscriptionPlan);

    SubscriptionPlanResponse
    updateSubscriptionPlan( Long id ,UpdateSubscriptionPlanRequest subscriptionPlan);

    void deletePlanById(Long id);

    PageResponse<SubscriptionPlanResponse>
           getAllSubscriptionPlan(Pageable pageable);

    PageResponse<SubscriptionPlanResponse>
            getAllActiveSubscriptionPlan(Pageable pageable);

}
