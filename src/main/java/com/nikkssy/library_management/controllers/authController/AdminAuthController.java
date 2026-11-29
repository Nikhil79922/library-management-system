
package com.nikkssy.library_management.controllers.authController;

import com.nikkssy.library_management.dto.Users.UserResponse;
import com.nikkssy.library_management.dto.auth.request.LoginRequest;
import com.nikkssy.library_management.dto.auth.response.AuthResult;
import com.nikkssy.library_management.dto.auth.response.AuthResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.services.helper.cookies.AuthCookieManagement;

import com.nikkssy.library_management.services.impl.auth.AuthServiceImpl;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/admin/auth")
@RequiredArgsConstructor
@Tag(
        name = "Admin Authentication",
        description = "Authentication, token management and session management for administrators"
)
public class AdminAuthController {

    private final AuthServiceImpl authService;
    private final AuthCookieManagement cookieManagement;

    @Operation(
            summary = "Admin login",
            description = "Authenticates an administrator and returns access-token details. Sets the refresh token as an HTTP cookie."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Admin logged in successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request"),
            @ApiResponse(responseCode = "401", description = "Invalid credentials"),
            @ApiResponse(responseCode = "403", description = "Administrator access denied")
    })
    @PostMapping("/login")
    public ResponseEntity<SuccessResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request
    ) {

        AuthResult result = authService.adminLogin(request);

        ResponseCookie cookie =
                cookieManagement.createRefreshTokenCookie(
                        result.refreshToken().refreshToken(),
                        result.refreshToken().expiryDate()
                );

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(
                        new SuccessResponse<>(
                                true,
                                "Admin logged in successfully.",
                                result.authResponse(),
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }

    @Operation(
            summary = "Refresh admin tokens",
            description = "Uses the refreshToken cookie to generate a new access token and refresh token."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tokens refreshed successfully"),
            @ApiResponse(responseCode = "401", description = "Missing, expired or invalid refresh token")
    })
    @PostMapping("/refresh-token")
    public ResponseEntity<SuccessResponse<AuthResponse>> refreshToken(
            @Parameter(
                    description = "Refresh token issued during admin login",
                    in = ParameterIn.COOKIE,
                    required = true
            )
            @CookieValue("refreshToken") String refreshToken
    ) {

        AuthResult result = authService.refreshToken(refreshToken);

        ResponseCookie cookie =
                cookieManagement.createRefreshTokenCookie(
                        result.refreshToken().refreshToken(),
                        result.refreshToken().expiryDate()
                );

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(
                        new SuccessResponse<>(
                                true,
                                "Admin tokens refreshed successfully.",
                                result.authResponse(),
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }

    @Operation(
            summary = "Admin logout",
            description = "Revokes the current refresh-token session and clears the refreshToken cookie."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Admin logged out successfully")
    })
    @PostMapping("/logout")
    public ResponseEntity<SuccessResponse<Void>> logout(
            @Parameter(
                    description = "Refresh token cookie",
                    in = ParameterIn.COOKIE
            )
            @CookieValue(
                    value = "refreshToken",
                    required = false
            ) String refreshToken
    ) {

        if (refreshToken != null && !refreshToken.isBlank()) {
            authService.logOut(refreshToken);
        }

        ResponseCookie cookie =
                cookieManagement.clearRefreshTokenCookie();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(
                        new SuccessResponse<>(
                                true,
                                "Admin logged out successfully.",
                                null,
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }

    @Operation(
            summary = "Logout admin from all devices",
            description = "Revokes all refresh-token sessions associated with the authenticated administrator."
    )
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Logged out from all devices"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Administrator access denied")
    })
    @PostMapping("/logout-all")
    public ResponseEntity<SuccessResponse<Integer>> logoutAll(
            Authentication authentication
    ) {

        String username = authentication.getName();

        int revokedCount = authService.logOutAll(username);

        ResponseCookie cookie =
                cookieManagement.clearRefreshTokenCookie();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(
                        new SuccessResponse<>(
                                true,
                                "Admin logged out from all devices successfully.",
                                revokedCount,
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }

    @Operation(
            summary = "Get admin profile",
            description = "Returns the profile details of the currently authenticated administrator."
    )
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profile fetched successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Administrator access denied")
    })
    @GetMapping("/profile")
    public ResponseEntity<SuccessResponse<UserResponse>> getProfile() {

        UserResponse resData = authService.getCurrentUser();

        return ResponseEntity.status(HttpStatus.OK).body(
                new SuccessResponse<>(
                        true,
                        "Logged in user detail fetched successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}
