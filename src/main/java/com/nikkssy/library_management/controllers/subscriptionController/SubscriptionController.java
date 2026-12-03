
package com.nikkssy.library_management.controllers.subscriptionController;

import com.nikkssy.library_management.dto.Subscriptions.request.CreateSubscriptionRequest;
import com.nikkssy.library_management.dto.Subscriptions.response.SubscriptionResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.services.impl.SubscriptionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/subscriptions")
@RequiredArgsConstructor
@Tag(
        name = "User - Subscriptions",
        description = "Operations for managing the authenticated user's subscription"
)
@SecurityRequirement(name = "bearerAuth")
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    @PostMapping
    @Operation(
            summary = "Subscribe to a plan",
            description = "Creates a pending subscription for the authenticated user."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Subscription created"),
            @ApiResponse(responseCode = "400", description = "Invalid subscription request"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Active subscription or pending payment already exists"),
            @ApiResponse(responseCode = "404", description = "Subscription plan not found")
    })
    public ResponseEntity<SuccessResponse<SubscriptionResponse>>
    subscribe(
            @Valid @RequestBody CreateSubscriptionRequest request
    ) {

        SubscriptionResponse response =
                subscriptionService.subscribe(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                new SuccessResponse<>(
                        true,
                        "Subscription created successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.CREATED.value()
                )
        );
    }

    @GetMapping("/me")
    @Operation(
            summary = "Get my active subscription",
            description = "Fetches the active subscription of the authenticated user."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active subscription fetched"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "404", description = "No active subscription found")
    })
    public ResponseEntity<SuccessResponse<SubscriptionResponse>>
    getMyActiveSubscription() {

        SubscriptionResponse response =
                subscriptionService.getUsersActiveSubscription();

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Active subscription fetched successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @PostMapping("/{subscriptionId}/cancel")
    @Operation(
            summary = "Cancel my subscription",
            description = "Cancels the authenticated user's active subscription."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Subscription cancelled"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Subscription cannot be cancelled"),
            @ApiResponse(responseCode = "404", description = "Subscription not found")
    })
    public ResponseEntity<SuccessResponse<SubscriptionResponse>>
    cancelMySubscription(
            @Parameter(
                    description = "Subscription ID",
                    example = "1"
            )
            @PathVariable Long subscriptionId,

            @Parameter(
                    description = "Reason for cancellation",
                    example = "No longer required"
            )
            @RequestParam String reason
    ) {

        SubscriptionResponse response =
                subscriptionService.cancelSubscription(subscriptionId, reason);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Subscription cancelled successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}
