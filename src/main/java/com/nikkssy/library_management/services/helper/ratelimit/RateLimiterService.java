
package com.nikkssy.library_management.services.helper.ratelimit;

import com.nikkssy.library_management.dto.ratelimit.RateLimitPolicy;
import com.nikkssy.library_management.dto.ratelimit.RateLimitResult;
import com.nikkssy.library_management.services.helper.ratelimit.strategy.RateLimitStrategy;
import com.nikkssy.library_management.services.helper.ratelimit.strategy.RateLimitStrategyResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RateLimiterService {

    private final RateLimitStrategyResolver strategyResolver;

    public RateLimitResult checkLimit(
            String key,
            RateLimitPolicy policy
    ) {

        RateLimitStrategy strategy =
                strategyResolver.resolve(policy.algorithm());

        return strategy.consume(key, policy);
    }
}
