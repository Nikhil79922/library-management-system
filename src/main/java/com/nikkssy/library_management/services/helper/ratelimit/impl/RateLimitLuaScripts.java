
package com.nikkssy.library_management.services.helper.ratelimit.impl;

import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

public final class RateLimitLuaScripts {

    private RateLimitLuaScripts() {}

    public static final RedisScript<List> SLIDING_WINDOW_LOG;
    public static final RedisScript<List> FIXED_WINDOW;
    public static final RedisScript<List> TOKEN_BUCKET;

    static {

        // SLIDING WINDOW LOG
        DefaultRedisScript<List> slidingWindowScript =
                new DefaultRedisScript<>();

        slidingWindowScript.setScriptText("""
                -- Get Redis server time in milliseconds
                local time = redis.call('TIME')
                local now = (tonumber(time[1]) * 1000)
                           + math.floor(tonumber(time[2]) / 1000)

                local window = tonumber(ARGV[1])
                local limit = tonumber(ARGV[2])
                local requestId = ARGV[3]

                local windowStart = now - window

                -- Remove expired requests
                redis.call(
                    'ZREMRANGEBYSCORE',
                    KEYS[1],
                    '-inf',
                    windowStart
                )

                -- Count requests in the current window
                local currentCount = redis.call('ZCARD', KEYS[1])

                -- Reject when limit is reached
                if currentCount >= limit then

                    local oldest = redis.call(
                        'ZRANGE',
                        KEYS[1],
                        0,
                        0,
                        'WITHSCORES'
                    )

                    local retryAfter = 0

                    if #oldest > 0 then
                        retryAfter = math.max(
                            0,
                            tonumber(oldest[2]) + window - now
                        )
                    end

                    return {
                        0,
                        currentCount,
                        0,
                        retryAfter
                    }
                end

                -- Record accepted request
                redis.call('ZADD', KEYS[1], now, requestId)

                -- Cleanup inactive keys
                redis.call('PEXPIRE', KEYS[1], window)

                currentCount = currentCount + 1

                return {
                    1,
                    currentCount,
                    limit - currentCount,
                    0
                }
                """);

        slidingWindowScript.setResultType(List.class);

        SLIDING_WINDOW_LOG = slidingWindowScript;


        // FIXED WINDOW
        DefaultRedisScript<List> fixedWindowScript =
                new DefaultRedisScript<>();

        fixedWindowScript.setScriptText("""
                -- Get Redis server time in milliseconds
                local time = redis.call('TIME')
                local now = (tonumber(time[1]) * 1000)
                           + math.floor(tonumber(time[2]) / 1000)

                local window = tonumber(ARGV[1])
                local limit = tonumber(ARGV[2])

                -- Calculate the fixed window boundary
                local windowStart = math.floor(now / window) * window
                local windowEnd = windowStart + window

                -- Create a unique key for this fixed window
                local windowKey = KEYS[1] .. ':' .. windowStart

                -- Increment the counter
                local currentCount = redis.call('INCR', windowKey)

                -- Set expiry only on the first request
                if currentCount == 1 then
                    redis.call('PEXPIREAT', windowKey, windowEnd)
                end

                local remaining = math.max(0, limit - currentCount)
                local retryAfter = math.max(0, windowEnd - now)

                -- Reject if limit is exceeded
                if currentCount > limit then
                    return {
                        0,
                        currentCount,
                        0,
                        retryAfter
                    }
                end

                return {
                    1,
                    currentCount,
                    remaining,
                    0
                }
                """);

        fixedWindowScript.setResultType(List.class);

        FIXED_WINDOW = fixedWindowScript;



        // TOKEN BUCKET
        DefaultRedisScript<List> tokenBucketScript =
                new DefaultRedisScript<>();

        tokenBucketScript.setScriptText("""
        -- Get Redis server time in milliseconds
        local time = redis.call('TIME')
        local now = (tonumber(time[1]) * 1000)
                   + math.floor(tonumber(time[2]) / 1000)

        local capacity = tonumber(ARGV[1])
        local refillRate = tonumber(ARGV[2])
        local requestCost = tonumber(ARGV[3])
        local idleTtl = tonumber(ARGV[4])

        -- Read existing bucket state
        local bucket = redis.call(
            'HMGET',
            KEYS[1],
            'tokens',
            'lastRefillTime'
        )

        local tokens = tonumber(bucket[1])
        local lastRefillTime = tonumber(bucket[2])

        -- Initialize bucket for the first request
        if tokens == nil then
            tokens = capacity
            lastRefillTime = now
        end

        -- Calculate elapsed time
        local elapsedMillis = math.max(
            0,
            now - lastRefillTime
        )

        local elapsedSeconds = elapsedMillis / 1000

        -- Refill tokens based on elapsed time
        tokens = math.min(
            capacity,
            tokens + (elapsedSeconds * refillRate)
        )

        -- Check whether enough tokens are available
        local allowed = 0
        local retryAfter = 0

        if tokens >= requestCost then

            -- Consume tokens
            tokens = tokens - requestCost
            allowed = 1

        else

            -- Calculate time required to refill missing tokens
            local deficit = requestCost - tokens

            retryAfter = math.ceil(
                (deficit / refillRate) * 1000
            )
        end

        -- Persist updated bucket state
        redis.call(
            'HSET',
            KEYS[1],
            'tokens',
            tostring(tokens),
            'lastRefillTime',
            tostring(now)
        )

        -- Keep bucket alive long enough to refill completely
        local fullRefillMillis = math.ceil(
            (capacity / refillRate) * 1000
        )

        local ttl = math.max(
            idleTtl,
            fullRefillMillis
        )

        redis.call('PEXPIRE', KEYS[1], ttl)

        -- Return:
        -- allowed, available tokens, retry after milliseconds
        return {
            allowed,
            tokens,
            retryAfter
        }
        """);

        tokenBucketScript.setResultType(List.class);

        TOKEN_BUCKET = tokenBucketScript;

    }

}
