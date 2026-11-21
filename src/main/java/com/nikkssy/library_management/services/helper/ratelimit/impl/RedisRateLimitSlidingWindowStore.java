
package com.nikkssy.library_management.services.helper.ratelimit.impl;

import com.nikkssy.library_management.dto.ratelimit.RateLimitPolicy;
import com.nikkssy.library_management.dto.ratelimit.RateLimitResult;
import com.nikkssy.library_management.services.helper.ratelimit.strategy.RateLimitStrategy;
import com.nikkssy.library_management.services.helper.redis.RedisScriptExecutor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository("slidingWindowLogStrategy")
@RequiredArgsConstructor
public class RedisRateLimitSlidingWindowStore implements RateLimitStrategy {

    private final RedisScriptExecutor redisScriptExecutor;

    @Override
    public RateLimitResult consume(
            String key,
            RateLimitPolicy policy
    ) {

        List<?> result = redisScriptExecutor.execute(
                RateLimitLuaScripts.SLIDING_WINDOW_LOG,
                List.of(key),
                String.valueOf(policy.window().toMillis()),
                String.valueOf(policy.limit()),
                UUID.randomUUID().toString()
        );

        boolean allowed = ((Number) result.get(0)).longValue() == 1;

        long attempts = ((Number) result.get(1)).longValue();

        long remainingAttempts = ((Number) result.get(2)).longValue();

        long retryAfterMillis = ((Number) result.get(3)).longValue();

        return new RateLimitResult(
                allowed,
                policy.limit(),
                attempts,
                remainingAttempts,
                retryAfterMillis
        );
    }

}
