
package com.nikkssy.library_management.config.rateLimit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class RateLimitPolicyResolver {

    public List<String> resolve(HttpServletRequest request) {

        String path = request.getServletPath();
        String method = request.getMethod();

        // ==================================
        // GOOGLE OAUTH INITIATION
        // ==================================

        if (HttpMethod.GET.matches(method)
                && path.startsWith("/oauth2/authorization/")) {
            return List.of("oauth2-initiation-ip");
        }

        // ==================================
        // PASSWORD LOGIN
        // ==================================

        if (isPost(method, path,
                "/api/auth/login",
                "/api/admin/auth/login",
                "/api/auth/registration/resume"
                )) {
            return List.of("login-ip", "login-identifier");
        }

        // ==================================
        // OTP GENERATION
        // ==================================

        if (isPost(method, path,
                "/api/auth//otp/email/resend",
                "/api/auth/otp/phone/send",
                "/api/auth/otp/login/email/send",
                "/api/auth/otp/login/phone/send")) {
            return List.of("otp-send-ip", "otp-send-identifier");
        }

        // ==================================
        // OTP VERIFICATION
        // ==================================

        if (isPost(method, path,
                "/api/auth/otp/email/verify",
                "/api/auth/otp/phone/verify",
                "/api/auth/otp/login/email/verify",
                "/api/auth/otp/login/phone/verify")) {
            return List.of("otp-verify-ip", "otp-verify-identifier");
        }

        // ==================================
        // REGISTRATION
        // ==================================

        if (isPost(method, path, "/api/auth/signup")) {
            return List.of("registration-ip");
        }

        // ==================================
        // PASSWORD RESET
        // ==================================

        if (isPost(method, path, "/api/auth/forgot-password")) {
            return List.of("forgot-password-ip");
        }

        if (isPost(method, path, "/api/auth/reset-password")) {
            return List.of("reset-password-ip");
        }

        // ==================================
        // TOKEN MANAGEMENT
        // ==================================

        if (isPost(method, path,
                "/api/auth/refresh-token",
                "/api/admin/auth/refresh-token")) {
            return List.of("refresh-token-ip");
        }

        // Logout endpoints are currently covered
        // by the general IP policy.
        if (isPost(method, path,
                "/api/auth/logout",
                "/api/admin/auth/logout")) {
            return List.of("general-api-ip");
        }

        // ==================================
        // ADMIN APIs
        // ==================================

        if (path.startsWith("/api/admin/")) {
            return List.of(
                    "admin-api-ip",
                    "admin-api-user"
            );
        }

        // ==================================
        // GENERAL API FALLBACK
        // ==================================

        if (path.startsWith("/api/")) {
            return List.of(
                    "general-api-ip",
                    "general-api-user"
            );
        }

        return List.of();
    }

    private boolean isPost(
            String method,
            String path,
            String... paths
    ) {
        if (!HttpMethod.POST.matches(method)) {
            return false;
        }

        for (String candidate : paths) {
            if (candidate.equals(path)) {
                return true;
            }
        }

        return false;
    }
}
