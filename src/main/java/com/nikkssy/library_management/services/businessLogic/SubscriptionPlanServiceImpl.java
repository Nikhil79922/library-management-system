package com.nikkssy.library_management.services.businessLogic;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.subscriptionPlan.request.CreateSubscriptionPlanRequest;
import com.nikkssy.library_management.dto.subscriptionPlan.request.UpdateSubscriptionPlanRequest;
import com.nikkssy.library_management.dto.subscriptionPlan.response.SubscriptionPlanResponse;
import com.nikkssy.library_management.entity.SubscriptionPlan;
import com.nikkssy.library_management.exception.NotFoundException;
import com.nikkssy.library_management.mapper.SubscriptionPlanMapper;
import com.nikkssy.library_management.repository.SubscriptionPlanRepository;
import com.nikkssy.library_management.services.impl.SubscriptionPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Pageable;

@Service
@RequiredArgsConstructor
public class SubscriptionPlanServiceImpl implements SubscriptionPlanService {

    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionPlanMapper subscriptionPlanMapper;

    @Override
    @Transactional
    public SubscriptionPlanResponse createSubscriptionPlan(
            CreateSubscriptionPlanRequest request
    ) {
        if (subscriptionPlanRepository.existsByPlanCode(request.planCode())) {
            throw new DuplicateKeyException("Plan code already exists");
        }

        SubscriptionPlan subscriptionPlan =
                subscriptionPlanMapper.toEntity(request);

        SubscriptionPlan savedEntity =
                subscriptionPlanRepository.save(subscriptionPlan);

        return subscriptionPlanMapper.toResponse(savedEntity);
    }

    @Override
    @Transactional
    public SubscriptionPlanResponse updateSubscriptionPlan(
            Long id,
            UpdateSubscriptionPlanRequest request
    ) {
        SubscriptionPlan subsPlan = subscriptionPlanRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Subscription plan not found with id: " + id
                ));

        if (!subsPlan.getPlanCode().equals(request.planCode())
                && subscriptionPlanRepository.existsByPlanCode(request.planCode())) {
            throw new DuplicateKeyException("Plan code already exists");
        }

        subscriptionPlanMapper.updateEntity(request, subsPlan);

        return subscriptionPlanMapper.toResponse(subsPlan);
    }

    @Override
    @Transactional
    public void deletePlanById(Long id) {
        SubscriptionPlan subsPlan = subscriptionPlanRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Plan id not found with id: " + id
                ));

        subscriptionPlanRepository.delete(subsPlan);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SubscriptionPlanResponse> getAllSubscriptionPlan(
            Pageable pageable
    ) {
        Page<SubscriptionPlanResponse> pageData =
                subscriptionPlanRepository.findAll(pageable).map(
                        subscriptionPlanMapper::toResponse
                );

        return PageResponse.from(pageData);
    }

    @Override
    public PageResponse<SubscriptionPlanResponse> getAllActiveSubscriptionPlan(Pageable pageable) {
        Page<SubscriptionPlanResponse> pageData =
                subscriptionPlanRepository.findAllByActiveTrue(pageable);

        return PageResponse.from(pageData);
    }
}
