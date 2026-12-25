package com.subos.lottery.common.ratelimit;

import java.lang.reflect.Method;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.subos.lottery.common.exception.RateLimitExceededException;

@Aspect
@Component
public class RateLimitAspect {

    private static final Logger log = LoggerFactory.getLogger(RateLimitAspect.class);

    private final RedisFixedWindowRateLimiter rateLimiter;
    private final ExpressionParser expressionParser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    public RateLimitAspect(RedisFixedWindowRateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Around("@annotation(rateLimit)")
    public Object enforceRateLimit(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        String subject = resolveSubject(method, joinPoint.getArgs(), rateLimit.keyExpression());
        String rateLimitName = StringUtils.hasText(rateLimit.name())
                ? rateLimit.name()
                : method.getDeclaringClass().getSimpleName() + "." + method.getName();
        String redisKey = "rate-limit:" + rateLimitName + ":" + subject;

        RedisFixedWindowRateLimiter.RateLimitDecision decision =
                rateLimiter.tryAcquire(redisKey, rateLimit.limit(), rateLimit.windowSeconds());

        if (!decision.allowed()) {
            log.info("Rate limit exceeded for key {}", redisKey);
            throw new RateLimitExceededException(decision.retryAfterSeconds());
        }

        return joinPoint.proceed();
    }

    private String resolveSubject(Method method, Object[] arguments, String keyExpression) {
        if (!StringUtils.hasText(keyExpression)) {
            return method.getDeclaringClass().getSimpleName() + "." + method.getName();
        }

        MethodBasedEvaluationContext context = new MethodBasedEvaluationContext(
                null,
                method,
                arguments,
                parameterNameDiscoverer
        );
        Object evaluated = expressionParser.parseExpression(keyExpression).getValue(context);
        return evaluated == null ? "anonymous" : String.valueOf(evaluated);
    }
}
