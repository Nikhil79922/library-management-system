
package com.nikkssy.library_management.controllers.subscriptionPlanController;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.subscriptionPlan.request.CreateSubscriptionPlanRequest;
import com.nikkssy.library_management.dto.subscriptionPlan.request.UpdateSubscriptionPlanRequest;
import com.nikkssy.library_management.dto.subscriptionPlan.response.SubscriptionPlanResponse;

import com.nikkssy.library_management.services.impl.SubscriptionPlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/admin/subscription-plans")
@RequiredArgsConstructor
@Tag(
        name = "Admin - Subscription Plans",
        description = "Administrative operations for managing subscription plans"
)
@SecurityRequirement(name = "bearerAuth")
public class AdminSubscriptionPlanController {

    private final SubscriptionPlanService subscriptionPlanService;

    @PostMapping
    @Operation(
            summary = "Create subscription plan",
            description = "Creates a new subscription plan. Requires ADMIN role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Subscription plan created"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Admin access required"),
            @ApiResponse(responseCode = "409", description = "Plan code already exists")
    })
    public ResponseEntity<SuccessResponse<SubscriptionPlanResponse>>
    createSubscriptionPlan(
            @Valid @RequestBody CreateSubscriptionPlanRequest request
    ) {
        SubscriptionPlanResponse response =
                subscriptionPlanService.createSubscriptionPlan(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                new SuccessResponse<>(
                        true,
                        "Subscription plan created successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.CREATED.value()
                )
        );
    }

    @PutMapping("/{id}")
    @Operation(
            summary = "Update subscription plan",
            description = "Updates an existing subscription plan. Requires ADMIN role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Subscription plan updated"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Admin access required"),
            @ApiResponse(responseCode = "404", description = "Subscription plan not found")
    })
    public ResponseEntity<SuccessResponse<SubscriptionPlanResponse>>
    updateSubscriptionPlan(
            @Parameter(description = "Subscription plan ID", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody UpdateSubscriptionPlanRequest request
    ) {
        SubscriptionPlanResponse response =
                subscriptionPlanService.updateSubscriptionPlan(id, request);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Subscription plan updated successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @DeleteMapping("/{id}")
    @Operation(
            summary = "Delete subscription plan",
            description = "Deletes a subscription plan. Requires ADMIN role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Subscription plan deleted"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Admin access required"),
            @ApiResponse(responseCode = "404", description = "Subscription plan not found")
    })
    public ResponseEntity<SuccessResponse<Void>>
    deleteSubscriptionPlan(
            @Parameter(description = "Subscription plan ID", example = "1")
            @PathVariable Long id
    ) {
        subscriptionPlanService.deletePlanById(id);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Subscription plan deleted successfully",
                        null,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @GetMapping
    @Operation(
            summary = "Get all subscription plans",
            description = "Returns a paginated list of subscription plans for administrators."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Subscription plans fetched"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Admin access required")
    })
    public ResponseEntity<SuccessResponse<PageResponse<SubscriptionPlanResponse>>>
    getAllSubscriptionPlans(
            @PageableDefault(
                    sort = "id",
                    direction = Sort.Direction.ASC
            ) Pageable pageable
    ) {
        PageResponse<SubscriptionPlanResponse> response =
                subscriptionPlanService.getAllSubscriptionPlan(pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Subscription plans fetched successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}
