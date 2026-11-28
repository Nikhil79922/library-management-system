package com.nikkssy.library_management.controllers;
import com.nikkssy.library_management.dto.Users.UserListResponse;
import com.nikkssy.library_management.dto.Users.UserResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.services.impl.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
public class UserController {

    private final UserService userService;

    @GetMapping("/profile/{userId}")
    public ResponseEntity<SuccessResponse<UserResponse>> getUserProfile(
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

    @GetMapping("/lists")
    public ResponseEntity<SuccessResponse<PageResponse<UserListResponse>>> getAllUsers(
            @PageableDefault(
                    sort = "id",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {
        if (pageable.getPageSize() < 1 || pageable.getPageSize() > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }
        PageResponse<UserListResponse> usersRes = userService.getAllUsers(pageable);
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

    @PatchMapping("/{userId}/disable")
    public ResponseEntity<SuccessResponse<Void>> disableUserAccount(
            @PathVariable Long userId
    ) {

        userService.disableUser(userId);

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(new SuccessResponse<>(
                        true,
                        "User account disabled successfully",
                        null,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                ));
    }

    @PatchMapping("/{userId}/enable")
    public ResponseEntity<SuccessResponse<Void>> enableUserAccount(
            @PathVariable Long userId
    ) {

        userService.enableUser(userId);

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(new SuccessResponse<>(
                        true,
                        "User account enabled successfully",
                        null,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                ));
    }
}
