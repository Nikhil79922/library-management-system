
package com.nikkssy.library_management.controllers.authController;

import com.nikkssy.library_management.dto.Users.UserResponse;
import com.nikkssy.library_management.dto.auth.request.*;
import com.nikkssy.library_management.dto.auth.response.AuthResult;
import com.nikkssy.library_management.dto.auth.response.AuthResponse;
import com.nikkssy.library_management.dto.auth.response.RegistrationResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.services.helper.cookies.AuthCookieManagement;
import com.nikkssy.library_management.services.impl.auth.AuthServiceImpl;
import com.nikkssy.library_management.services.impl.auth.PasswordResetServiceImpl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Validated
@Slf4j
@Tag(
        name = "User Authentication",
        description = "User registration, authentication, OTP verification, password management and session management APIs"
)
public class AuthController {

    private final AuthServiceImpl authService;
    private final PasswordResetServiceImpl passwordResetService;
    private final AuthCookieManagement cookieManagement;


    // =========================================
    // USER REGISTRATION
    // =========================================

    @Operation(
            summary = "Register a new user",
            description = "Initiates user registration. Email and phone verification are required to complete registration."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Registration initiated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid registration details")
    })
    @PostMapping("/signup")
    public ResponseEntity<SuccessResponse<RegistrationResponse>> register(
            @Valid @RequestBody RegisterRequest request
    ) {

        RegistrationResponse result = authService.register(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(
                        new SuccessResponse<>(
                                true,
                                "Registration initiated. Please verify your email and phone number.",
                                result,
                                LocalDateTime.now(),
                                HttpStatus.CREATED.value()
                        )
                );
    }


    // =========================================
    // REGISTRATION EMAIL OTP
    // =========================================

    @Operation(
            summary = "Resend registration email OTP",
            description = "Generates and sends a new email verification OTP for an existing registration."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Registration OTP sent successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request")
    })
    @PostMapping("/otp/email/resend")
    public ResponseEntity<SuccessResponse<Void>> resendRegistrationOtp(
            @Valid @RequestBody ResendRegistrationOtpRequest request
    ) {

        authService.resendRegistrationOtp(request.email());

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Registration OTP sent successfully.",
                        null,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    @Operation(
            summary = "Verify registration email OTP",
            description = "Verifies the email address using the OTP sent during registration."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Email verified successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid or expired OTP")
    })
    @PostMapping("/otp/email/verify")
    public ResponseEntity<SuccessResponse<RegistrationResponse>> verifyEmailOtp(
            @Valid @RequestBody VerifyEmailOtpRequest request
    ) {

        RegistrationResponse result = authService.verifyEmailOtp(
                request.email(),
                request.otp()
        );

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Email verified successfully.",
                        result,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // REGISTRATION PHONE OTP
    // =========================================

    @Operation(
            summary = "Send registration phone OTP",
            description = "Generates and sends a phone verification OTP for the registered email account."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Phone verification OTP generated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request")
    })
    @PostMapping("/otp/phone/send")
    public ResponseEntity<SuccessResponse<RegistrationResponse>> sendPhoneOtp(
            @Valid @RequestBody SendPhoneOtpRequest request
    ) {

        RegistrationResponse result =
                authService.sendPhoneOtp(request.email());

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Phone verification OTP generated successfully.",
                        result,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    @Operation(
            summary = "Verify registration phone OTP",
            description = "Verifies the phone number and completes registration. Returns authentication details and sets the refresh-token cookie."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Registration completed successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid or expired OTP")
    })
    @PostMapping("/otp/phone/verify")
    public ResponseEntity<SuccessResponse<AuthResponse>> verifyPhoneOtp(
            @Valid @RequestBody VerifyPhoneOtpRequest request
    ) {

        AuthResult result = authService.verifyPhoneOtp(
                request.email(),
                request.otp()
        );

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
                                "Registration completed successfully.",
                                result.authResponse(),
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    // =========================================
    // GOOGLE AUTHENTICATION
    // =========================================

    @Operation(
            summary = "Register phone number using Google authentication",
            description = "Saves the phone number for the currently authenticated Google OIDC user. Requires an authenticated Google session."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Phone details saved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid phone registration details"),
            @ApiResponse(responseCode = "401", description = "Google authentication required")
    })
    @PostMapping("/phone/register")
    public ResponseEntity<SuccessResponse<RegistrationResponse>> registerPhone(
            @Valid @RequestBody RegisterPhoneRequest request,
            @AuthenticationPrincipal OidcUser oidcUser
    ) {

        if (oidcUser == null) {
            throw new OAuth2AuthenticationException(
                    "Google authentication required"
            );
        }

        RegistrationResponse result = authService.registerPhone(
                oidcUser.getSubject(),
                request
        );

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Phone details saved. Please verify your OTP.",
                        result,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // PASSWORD AUTHENTICATION
    // =========================================

    @Operation(
            summary = "User login",
            description = "Authenticates a user using login credentials. Returns authentication details and sets the refresh-token cookie."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User logged in successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid login request"),
            @ApiResponse(responseCode = "401", description = "Invalid credentials")
    })
    @PostMapping("/login")
    public ResponseEntity<SuccessResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request
    ) {

        AuthResult result = authService.login(request);

        ResponseCookie cookie = cookieManagement.createRefreshTokenCookie(
                result.refreshToken().refreshToken(),
                result.refreshToken().expiryDate()
        );

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(
                        new SuccessResponse<>(
                                true,
                                "User logged in successfully",
                                result.authResponse(),
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    @Operation(
            summary = "Resume incomplete registration",
            description = "Resumes an incomplete password-based registration and initiates the required verification process."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Verification codes sent successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid registration credentials")
    })
    @PostMapping("/registration/resume")
    public ResponseEntity<SuccessResponse<RegistrationResponse>> resumeRegistration(
            @Valid @RequestBody LoginRequest request
    ) {

        RegistrationResponse result = authService.resumeRegistration(request);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Verification code sent. Please complete your registration.",
                        result,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // TOKEN MANAGEMENT
    // =========================================

    @Operation(
            summary = "Refresh authentication tokens",
            description = "Uses the refreshToken cookie to generate new access and refresh tokens. The response updates the refresh-token cookie."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tokens refreshed successfully"),
            @ApiResponse(responseCode = "401", description = "Missing, expired or invalid refresh token")
    })
    @PostMapping("/refresh-token")
    public ResponseEntity<SuccessResponse<AuthResponse>> refreshToken(
            @CookieValue("refreshToken") String refreshToken
    ) {

        AuthResult result = authService.refreshToken(refreshToken);

        ResponseCookie cookie = cookieManagement.createRefreshTokenCookie(
                result.refreshToken().refreshToken(),
                result.refreshToken().expiryDate()
        );

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(
                        new SuccessResponse<>(
                                true,
                                "Tokens refreshed successfully",
                                result.authResponse(),
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    // =========================================
    // SESSION MANAGEMENT
    // =========================================

    @Operation(
            summary = "User logout",
            description = "Revokes the current refresh-token session, if provided, and clears the refreshToken cookie."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User logged out successfully")
    })
    @PostMapping("/logout")
    public ResponseEntity<SuccessResponse<Void>> logout(
            @CookieValue(
                    value = "refreshToken",
                    required = false
            ) String refreshToken
    ) {

        if (refreshToken != null && !refreshToken.isBlank()) {
            authService.logOut(refreshToken);
        }

        ResponseCookie cookie = cookieManagement.clearRefreshTokenCookie();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(
                        new SuccessResponse<>(
                                true,
                                "User logged out successfully",
                                null,
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    @Operation(
            summary = "Logout from all devices",
            description = "Revokes all active refresh-token sessions associated with the authenticated user."
    )
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User logged out from all devices successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    @PostMapping("/logout-all")
    public ResponseEntity<SuccessResponse<Integer>> logoutAll(
            Authentication authentication
    ) {

        String username = authentication.getName();

        int revokedCount = authService.logOutAll(username);

        ResponseCookie cookie = cookieManagement.clearRefreshTokenCookie();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(
                        new SuccessResponse<>(
                                true,
                                "User logged out from all devices successfully",
                                revokedCount,
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    // =========================================
    // PASSWORD RESET
    // =========================================

    @Operation(
            summary = "Request password reset",
            description = "Requests a password reset email. The response intentionally does not reveal whether the supplied email belongs to an account."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password reset request processed successfully")
    })
    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(
            @RequestBody ForgotPasswordRequest request
    ) {

        passwordResetService.forgotPassword(request.email());

        return ResponseEntity.ok()
                .body(
                        new SuccessResponse<>(
                                true,
                                "If an account exists with this email, a password reset link has been sent",
                                null,
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    @Operation(
            summary = "Reset user password",
            description = "Resets the user's password using a valid password-reset token."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password reset successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid or expired reset token or invalid password")
    })
    @PostMapping("/reset-password")
    public ResponseEntity<SuccessResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request
    ) {

        passwordResetService.resetPassword(
                request.token(),
                request.newPassword()
        );

        return ResponseEntity.ok()
                .body(
                        new SuccessResponse<>(
                                true,
                                "Password has been reset successfully",
                                null,
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    // =========================================
    // EMAIL OTP LOGIN
    // =========================================

    @Operation(
            summary = "Send email login OTP",
            description = "Initiates passwordless authentication by sending an email OTP. The response does not disclose account eligibility."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OTP request processed successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request")
    })
    @PostMapping("/otp/login/email/send")
    public ResponseEntity<SuccessResponse<Void>> sendEmailLoginOtp(
            @Valid @RequestBody EmailOtpLoginRequest request
    ) {

        authService.sendEmailLoginOtp(request);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "If an eligible account exists, an OTP has been sent.",
                        null,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    @Operation(
            summary = "Verify email login OTP",
            description = "Verifies the email login OTP and authenticates the user. Sets the refresh-token cookie."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User logged in successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid or expired OTP")
    })
    @PostMapping("/otp/login/email/verify")
    public ResponseEntity<SuccessResponse<AuthResponse>> verifyEmailLoginOtp(
            @Valid @RequestBody VerifyEmailOtpLoginRequest request
    ) {

        AuthResult result = authService.verifyEmailLoginOtp(request);

        ResponseCookie cookie = cookieManagement.createRefreshTokenCookie(
                result.refreshToken().refreshToken(),
                result.refreshToken().expiryDate()
        );

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(
                        new SuccessResponse<>(
                                true,
                                "User logged in successfully.",
                                result.authResponse(),
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    // =========================================
    // PHONE OTP LOGIN
    // =========================================

    @Operation(
            summary = "Send phone login OTP",
            description = "Initiates passwordless authentication by sending a phone OTP. The response does not disclose account eligibility."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OTP request processed successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request")
    })
    @PostMapping("/otp/login/phone/send")
    public ResponseEntity<SuccessResponse<Void>> sendPhoneLoginOtp(
            @Valid @RequestBody PhoneOtpLoginRequest request
    ) {

        authService.sendPhoneLoginOtp(request);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "If an eligible account exists, an OTP has been sent.",
                        null,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    @Operation(
            summary = "Verify phone login OTP",
            description = "Verifies the phone login OTP and authenticates the user. Sets the refresh-token cookie."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User logged in successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid or expired OTP")
    })
    @PostMapping("/otp/login/phone/verify")
    public ResponseEntity<SuccessResponse<AuthResponse>> verifyPhoneLoginOtp(
            @Valid @RequestBody VerifyPhoneOtpLoginRequest request
    ) {

        AuthResult result = authService.verifyPhoneLoginOtp(request);

        ResponseCookie cookie = cookieManagement.createRefreshTokenCookie(
                result.refreshToken().refreshToken(),
                result.refreshToken().expiryDate()
        );

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(
                        new SuccessResponse<>(
                                true,
                                "User logged in successfully.",
                                result.authResponse(),
                                LocalDateTime.now(),
                                HttpStatus.OK.value()
                        )
                );
    }


    // =========================================
    // USER PROFILE
    // =========================================

    @Operation(
            summary = "Get current user profile",
            description = "Returns the profile details of the currently authenticated user."
    )
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User profile fetched successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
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
