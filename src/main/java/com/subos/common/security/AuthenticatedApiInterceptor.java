package com.subos.common.security;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.subos.common.exception.UnauthenticatedException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class AuthenticatedApiInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        boolean requiresAuthentication = AnnotatedElementUtils.hasAnnotation(handlerMethod.getMethod(), AuthenticatedApi.class)
                || AnnotatedElementUtils.hasAnnotation(handlerMethod.getBeanType(), AuthenticatedApi.class);
        if (!requiresAuthentication) {
            return true;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || !(authentication.getPrincipal() instanceof ApiPrincipal)) {
            throw new UnauthenticatedException("Authentication is required. Provide a valid API key or bearer token.");
        }
        return true;
    }
}
