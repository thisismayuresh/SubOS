package com.subos.common.security;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.subos.auth.repository.UserAccountRepository;
import com.subos.common.api.ApiError;
import com.subos.common.exception.ErrorCode;
import com.subos.entity.UserAccount;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final UserAccountRepository userAccountRepository;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserAccountRepository userAccountRepository,
            ObjectMapper objectMapper
    ) {
        this.jwtService = jwtService;
        this.userAccountRepository = userAccountRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authorization.substring(BEARER_PREFIX.length()).trim();
        Optional<JwtService.AccessTokenClaims> parsedClaims = jwtService.parse(token);
        if (parsedClaims.isEmpty()) {
            SecurityContextHolder.clearContext();
            writeError(response, "Access token is invalid or expired.");
            return;
        }

        JwtService.AccessTokenClaims claims = parsedClaims.get();
        Optional<UserAccount> user = userAccountRepository.findById(claims.userId())
                .filter(UserAccount::isActive)
                .filter(candidate -> candidate.getProjectId().equals(claims.projectId()))
                .filter(candidate -> candidate.getEmail().equals(claims.email()));
        if (user.isEmpty()) {
            SecurityContextHolder.clearContext();
            writeError(response, "Access token is invalid or expired.");
            return;
        }

        ApiPrincipal principal = new ApiPrincipal(user.get().getProjectId(), null, user.get().getId());
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal,
                token,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);
        filterChain.doFilter(request, response);
    }

    private void writeError(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiError error = ApiError.of(
                HttpStatus.UNAUTHORIZED.value(),
                HttpStatus.UNAUTHORIZED.getReasonPhrase(),
                ErrorCode.UNAUTHENTICATED.name(),
                message,
                null
        );
        objectMapper.writeValue(response.getWriter(), error);
    }
}
