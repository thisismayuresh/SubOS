package com.subos.lottery.common.ratelimit;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

@Component
public class RedisFixedWindowRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisFixedWindowRateLimiter.class);

    private static final DefaultRedisScript<List> FIXED_WINDOW_SCRIPT = new DefaultRedisScript<>(
            """
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
                redis.call('EXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('TTL', KEYS[1])
            if ttl < 0 then
                redis.call('EXPIRE', KEYS[1], ARGV[1])
                ttl = tonumber(ARGV[1])
            end
            return {current, ttl}
            """,
            List.class
    );

    private final StringRedisTemplate redisTemplate;
    private final Cache<String, LocalWindow> localWindows = Caffeine.newBuilder()
            .maximumSize(100_000)
            .expireAfterAccess(Duration.ofMinutes(10))
            .build();

    public RedisFixedWindowRateLimiter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public RateLimitDecision tryAcquire(String key, int limit, int windowSeconds) {
        List<?> result;
        try {
            result = redisTemplate.execute(
                    FIXED_WINDOW_SCRIPT,
                    List.of(key),
                    String.valueOf(windowSeconds)
            );
        } catch (DataAccessException redisException) {
            log.warn(
                    "Redis unavailable for rate limiter key '{}'; using local in-memory fallback on this instance ({}).",
                    key,
                    redisException.getMessage()
            );
            return tryAcquireLocally(key, limit, windowSeconds);
        }

        if (result == null || result.size() < 2) {
            return new RateLimitDecision(true, limit, 0);
        }

        long currentCount = ((Number) result.get(0)).longValue();
        long ttlSeconds = ((Number) result.get(1)).longValue();
        boolean allowed = currentCount <= limit;
        long remaining = Math.max(0, limit - currentCount);
        long retryAfterSeconds = allowed ? 0 : Math.max(ttlSeconds, 1);
        return new RateLimitDecision(allowed, remaining, retryAfterSeconds);
    }

    private RateLimitDecision tryAcquireLocally(String key, int limit, int windowSeconds) {
        long nowMillis = System.currentTimeMillis();
        long windowMillis = TimeUnit.SECONDS.toMillis(Math.max(1, windowSeconds));
        LocalWindow window = localWindows.asMap().compute(key, (ignored, currentWindow) -> {
            if (currentWindow == null || nowMillis - currentWindow.windowStartMillis() >= windowMillis) {
                return new LocalWindow(nowMillis, 1);
            }
            return new LocalWindow(currentWindow.windowStartMillis(), currentWindow.count() + 1);
        });

        long count = window == null ? 1 : window.count();
        long startMillis = window == null ? nowMillis : window.windowStartMillis();
        boolean allowed = count <= limit;
        long remaining = Math.max(0, limit - count);
        long retryAfterSeconds = 0;
        if (!allowed) {
            long remainingMillis = Math.max(1, windowMillis - (nowMillis - startMillis));
            retryAfterSeconds = Math.max(1, (remainingMillis + 999) / 1000);
        }
        return new RateLimitDecision(allowed, remaining, retryAfterSeconds);
    }

    private record LocalWindow(long windowStartMillis, long count) {
    }

    public record RateLimitDecision(boolean allowed, long remaining, long retryAfterSeconds) {
    }
}
