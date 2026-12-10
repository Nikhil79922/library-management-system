package com.nikkssy.library_management.controllers.subscriptionController;
import com.nikkssy.library_management.dto.subscriptions.response.SubscriptionResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.services.impl.SubscriptionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/admin/subscriptions")
@RequiredArgsConstructor
@Tag(
        name = "Admin - Subscriptions",
        description = "Administrative operations for managing user subscriptions"
)
@SecurityRequirement(name = "bearerAuth")
public class AdminSubscriptionController {

    private final SubscriptionService subscriptionService;

    @GetMapping
    @Operation(
            summary = "Get all subscriptions",
            description = "Returns a paginated list of all subscriptions. Requires ADMIN role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Subscriptions fetched successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Admin access required")
    })
    public ResponseEntity<SuccessResponse<PageResponse<SubscriptionResponse>>>
    getAllSubscriptions(
            @PageableDefault(
                    sort = "id",
                    direction = Sort.Direction.DESC
            )
            Pageable pageable
    ) {

        PageResponse<SubscriptionResponse> response =
                subscriptionService.getSubscriptions(pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Subscriptions fetched successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @GetMapping("/user/{userId}")
    @Operation(
            summary = "Get user's active subscription",
            description = "Fetches the active subscription of a specific user. Requires ADMIN role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active subscription fetched"),
            @ApiResponse(responseCode = "403", description = "Admin access required"),
            @ApiResponse(responseCode = "404", description = "User or active subscription not found")
    })
    public ResponseEntity<SuccessResponse<SubscriptionResponse>>
    getUsersActiveSubscription(
            @Parameter(
                    description = "User ID",
                    example = "1"
            )
            @PathVariable Long userId
    ) {

        SubscriptionResponse response =
                subscriptionService.getUsersActiveSubscriptionById(userId);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "User's active subscription fetched successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}

