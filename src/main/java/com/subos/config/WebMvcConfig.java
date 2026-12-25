package com.subos.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.subos.common.security.AuthenticatedApiInterceptor;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final AuthenticatedApiInterceptor authenticatedApiInterceptor;

    public WebMvcConfig(AuthenticatedApiInterceptor authenticatedApiInterceptor) {
        this.authenticatedApiInterceptor = authenticatedApiInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authenticatedApiInterceptor).addPathPatterns("/**");
    }
}
