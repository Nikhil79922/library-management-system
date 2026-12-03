package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.Subscriptions.request.CreateSubscriptionRequest;
import com.nikkssy.library_management.dto.Subscriptions.response.SubscriptionResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import org.springframework.data.domain.Pageable;

public interface SubscriptionService {

    SubscriptionResponse subscribe(CreateSubscriptionRequest request);

    SubscriptionResponse getUsersActiveSubscriptionById(Long id);

    SubscriptionResponse getUsersActiveSubscription();

    SubscriptionResponse cancelSubscription(Long subscriptionId , String reason);

    SubscriptionResponse activateSubscription(Long subscriptionId , Long paymentId);

    PageResponse<SubscriptionResponse> getSubscriptions(Pageable pageable);

    int deActivateExpiredSubscription();

}
