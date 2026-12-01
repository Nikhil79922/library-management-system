package com.nikkssy.library_management.repository;

import com.nikkssy.library_management.dto.subscriptionPlan.response.SubscriptionPlanResponse;
import com.nikkssy.library_management.entity.SubscriptionPlan;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, Long> {
  Boolean existsByPlanCode(String planCode);

  Optional<SubscriptionPlan> findByPlanCode(String planCode);

  Page<SubscriptionPlanResponse> findAllByActiveTrue(Pageable pageable);

  Page<SubscriptionPlan> findAll(Pageable pageable);

}
