package com.subos.common.security;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.subos.auth.service.AuthTokenService;
import com.subos.common.api.ApiError;
import com.subos.common.exception.ApiException;
import com.subos.common.exception.ErrorCode;
import com.subos.config.AppProperties;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private final AuthTokenService authTokenService;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public ApiKeyAuthenticationFilter(
            AuthTokenService authTokenService,
            AppProperties appProperties,
            ObjectMapper objectMapper
    ) {
        this.authTokenService = authTokenService;
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String apiKey = request.getHeader(appProperties.security().apiKeyHeader());
        String authorization = request.getHeader("Authorization");
        if (apiKey == null || apiKey.isBlank()
                || (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, "Bearer ".length()))) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            authenticateRequest(apiKey, request);
        } catch (ApiException exception) {
            SecurityContextHolder.clearContext();
            writeError(response, exception);
            return;
        } catch (IllegalArgumentException exception) {
            SecurityContextHolder.clearContext();
            writeError(response, new ApiException(
                    HttpStatus.BAD_REQUEST,
                    ErrorCode.VALIDATION_FAILED,
                    appProperties.security().projectHeader() + " header must be a valid UUID."
            ));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void authenticateRequest(String apiKey, HttpServletRequest request) {
        AuthTokenService.ResolvedToken resolvedToken = authTokenService.resolve(apiKey)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.UNAUTHORIZED,
                        ErrorCode.UNAUTHENTICATED,
                        "API key is invalid."
                ));

        String requestedProjectId = request.getHeader(appProperties.security().projectHeader());
        if (requestedProjectId != null && !requestedProjectId.isBlank()) {
            UUID parsedProjectId = UUID.fromString(requestedProjectId);
            if (!parsedProjectId.equals(resolvedToken.projectId())) {
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        ErrorCode.FORBIDDEN,
                        "API key does not belong to the requested project."
                );
            }
        }

        ApiPrincipal principal = new ApiPrincipal(resolvedToken.projectId(), resolvedToken.id());
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal,
                apiKey,
                List.of(new SimpleGrantedAuthority("ROLE_PROJECT"))
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private void writeError(HttpServletResponse response, ApiException exception) throws IOException {
        response.setStatus(exception.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiError error = ApiError.of(
                exception.getStatus().value(),
                exception.getStatus().getReasonPhrase(),
                exception.getCode().name(),
                exception.getMessage(),
                null
        );
        objectMapper.writeValue(response.getWriter(), error);
    }
}
