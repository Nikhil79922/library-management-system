
package com.nikkssy.library_management.services.helper.ratelimit.impl;

import com.nikkssy.library_management.dto.ratelimit.RateLimitPolicy;
import com.nikkssy.library_management.dto.ratelimit.RateLimitResult;
import com.nikkssy.library_management.services.helper.ratelimit.strategy.RateLimitStrategy;
import com.nikkssy.library_management.services.helper.redis.RedisScriptExecutor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository("tokenBucketStrategy")
@RequiredArgsConstructor
public class RedisRateLimitTokenBucketStore implements RateLimitStrategy {

    private final RedisScriptExecutor redisScriptExecutor;

    @Override
    public RateLimitResult consume(
            String key,
            RateLimitPolicy policy
    ) {

        List<?> result = redisScriptExecutor.execute(
                RateLimitLuaScripts.TOKEN_BUCKET,
                List.of(key),
                String.valueOf(policy.capacity()),
                String.valueOf(policy.refillRatePerSecond()),
                String.valueOf(policy.requestCost()),
                String.valueOf(policy.idleTtl().toMillis())
        );

        boolean allowed = ((Number) result.get(0)).longValue() == 1;

        double availableTokens = ((Number) result.get(1)).doubleValue();

        long retryAfterMillis = ((Number) result.get(2)).longValue();

        return new RateLimitResult(
                allowed,
                (long) policy.capacity(),
                0,
                (long) Math.floor(availableTokens),
                retryAfterMillis
        );
    }
}
