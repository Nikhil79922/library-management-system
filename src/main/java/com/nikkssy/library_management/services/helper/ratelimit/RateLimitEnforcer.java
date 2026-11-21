
package com.nikkssy.library_management.services.helper.ratelimit;

import com.nikkssy.library_management.config.rateLimit.RateLimitKeyResolver;
import com.nikkssy.library_management.config.rateLimit.RateLimitProperties;
import com.nikkssy.library_management.dto.ratelimit.RateLimitPolicy;
import com.nikkssy.library_management.dto.ratelimit.RateLimitResult;
import com.nikkssy.library_management.exception.RateLimitExceededException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RateLimitEnforcer {

    private final RateLimitProperties rateLimitProperties;
    private final RateLimitKeyResolver keyResolver;
    private final RateLimiterService rateLimiterService;

    public RateLimitResult enforce(
            String policyName,
            String identifier
    ) {

        // 1. Retrieve the configured policy
        RateLimitPolicy policy = rateLimitProperties
                .policies()
                .get(policyName);

        if (policy == null) {
            throw new IllegalArgumentException(
                    "Rate limit policy not found: " + policyName
            );
        }

        // 2. Generate the Redis key
        String redisKey = keyResolver.resolve(
                policyName,
                identifier
        );

        RateLimitResult result = rateLimiterService.checkLimit(
                redisKey,
                policy
        );

        if (!result.allowed()) {
            throw new RateLimitExceededException(
                    result.retryAfterMillis()
            );
        }

        return result;
    }
}
