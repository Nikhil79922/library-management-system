
package com.nikkssy.library_management.controllers;

import com.nikkssy.library_management.dto.users.UserListResponse;
import com.nikkssy.library_management.dto.users.UserResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.services.impl.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.Parameter;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@Validated
@Slf4j
@Tag(
        name = "Admin - User Management",
        description = "Administrative APIs for viewing and managing user accounts"
)
@SecurityRequirement(name = "bearerAuth")
public class UserController {

    private final UserService userService;


    // =========================================
    // GET USER PROFILE
    // =========================================

    @Operation(
            summary = "Get user profile",
            description = "Retrieves the complete profile details of a user using their unique user ID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User profile retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    @GetMapping("/profile/{userId}")
    public ResponseEntity<SuccessResponse<UserResponse>> getUserProfile(

            @Parameter(description = "Unique ID of the user", example = "1")
            @PathVariable Long userId
    ) {

        UserResponse userRes = userService.getCurrentUser(userId);

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(
                        new SuccessResponse<>(
                                true,
                                "User Profile details fetched successfully",
                                userRes,
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    // =========================================
    // GET ALL USERS
    // =========================================

    @Operation(
            summary = "Get all users",
            description = "Retrieves a paginated list of users using a lightweight user projection. Results are sorted by ID in descending order by default. Page size must be between 1 and 100."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User list retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @GetMapping("/lists")
    public ResponseEntity<SuccessResponse<PageResponse<UserListResponse>>> getAllUsers(

            @ParameterObject
            @PageableDefault(
                    sort = "id",
                    direction = Sort.Direction.DESC
            )
            Pageable pageable
    ) {

        if (pageable.getPageSize() < 1 || pageable.getPageSize() > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }

        PageResponse<UserListResponse> usersRes =
                userService.getAllUsers(pageable);

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(
                        new SuccessResponse<>(
                                true,
                                "Users Profile details fetched successfully",
                                usersRes,
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    // =========================================
    // DISABLE USER ACCOUNT
    // =========================================

    @Operation(
            summary = "Disable user account",
            description = "Disables an existing user account using its user ID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User account disabled successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    @PatchMapping("/{userId}/disable")
    public ResponseEntity<SuccessResponse<Void>> disableUserAccount(

            @Parameter(description = "ID of the user account to disable", example = "1")
            @PathVariable Long userId
    ) {

        userService.disableUser(userId);

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(
                        new SuccessResponse<>(
                                true,
                                "User account disabled successfully",
                                null,
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    // =========================================
    // ENABLE USER ACCOUNT
    // =========================================

    @Operation(
            summary = "Enable user account",
            description = "Enables a previously disabled user account using its user ID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User account enabled successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    @PatchMapping("/{userId}/enable")
    public ResponseEntity<SuccessResponse<Void>> enableUserAccount(

            @Parameter(description = "ID of the user account to enable", example = "1")
            @PathVariable Long userId
    ) {

        userService.enableUser(userId);

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(
                        new SuccessResponse<>(
                                true,
                                "User account enabled successfully",
                                null,
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }
}
