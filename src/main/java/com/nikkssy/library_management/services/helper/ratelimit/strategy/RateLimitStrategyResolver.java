
package com.nikkssy.library_management.services.helper.ratelimit.strategy;

import com.nikkssy.library_management.entity.enums.RateLimitAlgorithm;
import com.nikkssy.library_management.exception.IllegalArgumentException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class RateLimitStrategyResolver {

    private final Map<String, RateLimitStrategy> strategies;

    public RateLimitStrategy resolve(RateLimitAlgorithm algorithm) {

        String strategyName = switch (algorithm) {
            case FIXED_WINDOW -> "fixedWindowStrategy";
            case SLIDING_WINDOW_LOG -> "slidingWindowLogStrategy";
            case TOKEN_BUCKET -> "tokenBucketStrategy";
        };

        RateLimitStrategy strategy = strategies.get(strategyName);

        if (strategy == null) {
            throw new IllegalArgumentException(
                    "No strategy found for: " + algorithm
            );
        }

        return strategy;
    }
}
