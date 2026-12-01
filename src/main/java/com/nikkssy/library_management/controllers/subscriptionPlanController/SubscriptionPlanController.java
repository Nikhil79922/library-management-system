
package com.nikkssy.library_management.controllers.subscriptionPlanController;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.subscriptionPlan.response.SubscriptionPlanResponse;
import com.nikkssy.library_management.services.impl.SubscriptionPlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/subscription-plans")
@RequiredArgsConstructor
@Tag(
        name = "Subscription Plans",
        description = "Public subscription plan APIs"
)
public class SubscriptionPlanController {

    private final SubscriptionPlanService subscriptionPlanService;

    @GetMapping
    @Operation(
            summary = "Get available subscription plans",
            description = "Returns a paginated list of subscription plans available to users."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Plans fetched successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters")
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