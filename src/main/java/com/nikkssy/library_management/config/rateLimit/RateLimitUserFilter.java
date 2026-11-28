package com.nikkssy.library_management.config.rateLimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nikkssy.library_management.dto.commonRes.ErrorResponse;
import com.nikkssy.library_management.exception.RateLimitExceededException;
import com.nikkssy.library_management.model.CustomUserDetails;
import com.nikkssy.library_management.services.helper.ratelimit.RateLimitEnforcer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@RequiredArgsConstructor
public class RateLimitUserFilter extends OncePerRequestFilter {

    private final RateLimitPolicyResolver policyResolver;
    private final RateLimitEnforcer rateLimitEnforcer;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        List<String> userPolicies = policyResolver.resolve(request)
                .stream()
                .filter(policy -> policy.endsWith("-user"))
                .toList();

        if (userPolicies.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {

            filterChain.doFilter(request, response);
            return;
        }

        String userId = resolveUserId(authentication);

        if (userId == null || userId.isBlank()) {

            log.error(
                    "Unable to resolve internal user ID | method={} | path={}",
                    request.getMethod(),
                    request.getRequestURI()
            );

            response.sendError(HttpStatus.UNAUTHORIZED.value());
            return;
        }

        try {

            for (String policyName : userPolicies) {

                rateLimitEnforcer.enforce(
                        policyName,
                        "user:" + userId
                );
            }

            filterChain.doFilter(request, response);

        } catch (RateLimitExceededException exception) {

            writeRateLimitResponse(
                    request,
                    response,
                    exception
            );
        }
    }

    private String resolveUserId(Authentication authentication) {

        Object principal = authentication.getPrincipal();

        // Username/password authentication
        if (principal instanceof CustomUserDetails userDetails) {

            return String.valueOf(
                    userDetails.getUser().getId()
            );
        }

        // JWT authentication
        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {

            return jwtAuthentication.getToken()
                    .getClaimAsString("userId");
        }

        // Google OIDC session (phone registration / verification)
        if (principal instanceof OidcUser oidcUser) {

            return "google:" + oidcUser.getSubject();
        }

        return null;
    }

    private void writeRateLimitResponse(
            HttpServletRequest request,
            HttpServletResponse response,
            RateLimitExceededException exception
    ) throws IOException {

        long retryAfterSeconds = Math.max(
                1,
                (Math.max(0, exception.getRetryAfterMillis()) + 999) / 1000
        );

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        response.setHeader(
                HttpHeaders.RETRY_AFTER,
                String.valueOf(retryAfterSeconds)
        );

        response.setHeader(
                HttpHeaders.CACHE_CONTROL,
                "no-store"
        );

        log.warn(
                "User rate limit exceeded | method={} | path={} | retryAfter={}s",
                request.getMethod(),
                request.getRequestURI(),
                retryAfterSeconds
        );

        ErrorResponse errorResponse = new ErrorResponse(
                false,
                "Rate limit exceeded. Please try again later.",
                LocalDateTime.now(),
                HttpStatus.TOO_MANY_REQUESTS.value(),
                request.getRequestURI()
        );

        objectMapper.writeValue(
                response.getOutputStream(),
                errorResponse
        );
    }
}
