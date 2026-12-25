package com.subos.lottery.common.ratelimit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisFixedWindowRateLimiterTest {

    @Test
    void fallsBackToLocalFixedWindowWhenRedisIsUnavailable() {
        StringRedisTemplate unavailableRedis = new StringRedisTemplate() {
            @Override
            public <T> T execute(RedisScript<T> script, List<String> keys, Object... args) {
                throw new RedisConnectionFailureException("Redis is down");
            }
        };
        RedisFixedWindowRateLimiter rateLimiter = new RedisFixedWindowRateLimiter(unavailableRedis);

        assertTrue(rateLimiter.tryAcquire("rate-limit:test:subject", 2, 60).allowed());
        assertTrue(rateLimiter.tryAcquire("rate-limit:test:subject", 2, 60).allowed());

        RedisFixedWindowRateLimiter.RateLimitDecision rejected =
                rateLimiter.tryAcquire("rate-limit:test:subject", 2, 60);
        assertFalse(rejected.allowed());
        assertTrue(rejected.retryAfterSeconds() >= 1);
        assertTrue(rateLimiter.tryAcquire("rate-limit:test:other", 1, 60).allowed());
    }
}
