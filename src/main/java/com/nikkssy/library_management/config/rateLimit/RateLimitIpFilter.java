
package com.nikkssy.library_management.config.rateLimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nikkssy.library_management.dto.commonRes.ErrorResponse;
import com.nikkssy.library_management.exception.RateLimitExceededException;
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
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@RequiredArgsConstructor
public class RateLimitIpFilter extends OncePerRequestFilter {

    private final RateLimitPolicyResolver policyResolver;
    private final RateLimitEnforcer rateLimitEnforcer;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // CORS preflight requests should not consume rate-limit tokens.
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        List<String> policies = policyResolver.resolve(request);

        String clientIp = request.getRemoteAddr();

        try {
            for (String policyName : policies) {

                // This filter handles IP policies only.
                if (!policyName.endsWith("-ip")) {
                    continue;
                }

                rateLimitEnforcer.enforce(
                        policyName,
                        "ip:" + clientIp
                );
            }

            // All applicable IP policies passed.
            filterChain.doFilter(request, response);

        } catch (RateLimitExceededException exception) {

            writeRateLimitResponse(
                    request,
                    response,
                    exception
            );
        }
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
                "Rate limit exceeded | method={} | path={} | clientIp={} | retryAfter={}s",
                request.getMethod(),
                request.getRequestURI(),
                request.getRemoteAddr(),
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
