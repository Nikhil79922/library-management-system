package com.nikkssy.library_management.services.helper.ratelimit.strategy;

import com.nikkssy.library_management.dto.ratelimit.RateLimitPolicy;
import com.nikkssy.library_management.dto.ratelimit.RateLimitResult;

public interface RateLimitStrategy {

    RateLimitResult consume(
            String key,
            RateLimitPolicy policy
    );

}

