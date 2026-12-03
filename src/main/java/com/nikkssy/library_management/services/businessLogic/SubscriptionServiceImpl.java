package com.nikkssy.library_management.services.businessLogic;


import com.nikkssy.library_management.dto.Subscriptions.request.CreateSubscriptionRequest;
import com.nikkssy.library_management.dto.Subscriptions.response.SubscriptionResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.entity.Subscription;
import com.nikkssy.library_management.entity.SubscriptionPlan;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.exception.ForbiddenException;
import com.nikkssy.library_management.exception.NotFoundException;
import com.nikkssy.library_management.mapper.SubscriptionMapper;
import com.nikkssy.library_management.repository.SubscriptionPlanRepository;
import com.nikkssy.library_management.repository.SubscriptionRepository;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.services.impl.SubscriptionService;

import java.time.Instant;
import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SubscriptionServiceImpl implements SubscriptionService {

    private final SubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionMapper subscriptionMapper;


    @Override
    @Transactional
    public SubscriptionResponse subscribe(CreateSubscriptionRequest request) {

        // 1. Find subscription plan
        SubscriptionPlan plan = subscriptionPlanRepository
                .findById(request.planId())
                .orElseThrow(() ->
                        new NotFoundException(
                                "Subscription plan not found with id: " + request.planId()
                        )
                );

        // 2. Verify plan is active
        if (!plan.isActive()) {
            throw new ForbiddenException(
                    "This subscription plan is currently unavailable."
            );
        }
        //3. get user
        Users user = getCurrentUser();

        // 4. Prevent multiple active subscriptions
        boolean hasActiveSubscription =
                subscriptionRepository.existsByUser_IdAndActiveTrue(user.getId());

        if (hasActiveSubscription) {
            throw new ForbiddenException(
                    "You already have an active subscription."
            );
        }

        // 5. Prevent multiple pending/processing subscription payments
        boolean hasPendingPayment =
                subscriptionRepository.existsByUser_IdAndPaymentStatusIn(
                        user.getId(),
                        List.of(
                                PaymentStatus.PENDING,
                                PaymentStatus.PROCESSING
                        )
                );

        if (hasPendingPayment) {
            throw new ForbiddenException(
                    "You already have a subscription payment in progress."
            );
        }

        // 6. Create pending subscription
        Subscription subscription = subscriptionMapper.toEntity(
                request,
                user,
                plan
        );

        // 7. Persist subscription
        Subscription savedSubscription =
                subscriptionRepository.save(subscription);

        // 8. Payment gateway integration will be added here.
        // Do not activate the subscription until payment is verified.

        return subscriptionMapper.toResponse(savedSubscription);
    }

    @Override
    public SubscriptionResponse getUsersActiveSubscriptionById(Long userId) {

        Users userDetails = userRepository.findById(userId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "User is not found with id: " + userId
                        )
                );

        if (!userDetails.getEnabled()) {
            throw new ForbiddenException(
                    "User is not active. Please contact the support team."
            );
        }

        Subscription subscription = subscriptionRepository
                .findByUser_IdAndActiveTrue(userId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "No active subscription found for user id: " + userId
                        )
                );
        return subscriptionMapper.toResponse(subscription);
    }


    @Override
    @Transactional
    public SubscriptionResponse getUsersActiveSubscription() {

        Users userDetails = getCurrentUser();

        Subscription subscription = subscriptionRepository
                .findByUser_IdAndActiveTrue(userDetails.getId())
                .orElseThrow(() ->
                        new NotFoundException(
                                "No active subscription found for user id: " + userDetails.getId()
                        )
                );
        return subscriptionMapper.toResponse(subscription);
    }

    @Override
    @Transactional
    public SubscriptionResponse cancelSubscription(Long subscriptionId, String reason) {
        Subscription subs =
                subscriptionRepository.findByIdForUpdate(subscriptionId).orElseThrow(
                        () -> new NotFoundException(
                                "Subscription not found with id: " + subscriptionId
                        )
                );

        if(!subs.isActive()) {
            throw new ForbiddenException("Subscription is already inactive.");
        }

        //Mark subscription canceled
        subs.cancel(reason);
        return subscriptionMapper.toResponse(subs);
    }

    @Override
    @Transactional
    public SubscriptionResponse activateSubscription(Long subscriptionId, Long paymentId) {
        Subscription subs =
                subscriptionRepository.findById(subscriptionId).orElseThrow(
                        () -> new NotFoundException(
                                "Subscription not found with id: " + subscriptionId
                        )
                );
        // Create Payment request


        // Activate after payment verification
        subs.activate();
        subscriptionRepository.save(subs);

        return null;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SubscriptionResponse> getSubscriptions(Pageable pageable) {
        Page<SubscriptionResponse> subscriptions = subscriptionRepository.findAll(pageable)
                .map(subscriptionMapper::toResponse);
        return PageResponse.from(subscriptions);
    }

    @Override
    @Transactional
    public int deActivateExpiredSubscription() {
           return subscriptionRepository.deactivateExpiredSubscriptions(
                        PaymentStatus.CONFIRMED,
                        Instant.now()
                );
    }


    private Users getCurrentUser() {
        // 3. Get authenticated user
        String username = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        Users user = userRepository.findByUsernameForUpdate(username)
                .orElseThrow(() ->
                        new NotFoundException(
                                "User not found with username: " + username
                        )
                );

        // 4. Verify user is enabled
        if (!user.getEnabled()) {
            throw new ForbiddenException(
                    "Your account is inactive. Please contact support."
            );
        }
        return user;
    }
}
