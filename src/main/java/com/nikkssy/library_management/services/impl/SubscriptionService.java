package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.subscriptions.request.CreateSubscriptionRequest;
import com.nikkssy.library_management.dto.subscriptions.response.SubscriptionResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import org.springframework.data.domain.Pageable;

public interface SubscriptionService {

    SubscriptionResponse subscribe(CreateSubscriptionRequest request);

    SubscriptionResponse getUsersActiveSubscriptionById(Long id);

    SubscriptionResponse getUsersActiveSubscription();

    SubscriptionResponse cancelSubscription(Long subscriptionId , String reason);

    PageResponse<SubscriptionResponse> getSubscriptions(Pageable pageable);

    int deActivateExpiredSubscription();

}
