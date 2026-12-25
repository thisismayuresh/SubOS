package com.subos.lottery.auth.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.subos.lottery.auth.dto.AuthDtos.AuthTokenResponse;
import com.subos.lottery.auth.dto.AuthDtos.UpdateAuthRequest;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.auth.entity.AuthToken;
import com.subos.lottery.auth.repository.AuthTokenRepository;

@Service
public class AuthTokenService {

    private final AuthTokenRepository authTokenRepository;

    public AuthTokenService(AuthTokenRepository authTokenRepository) {
        this.authTokenRepository = authTokenRepository;
    }

    @Cacheable(cacheNames = "authTokens", key = "#apiKey")
    @Transactional(readOnly = true)
    public Optional<ResolvedToken> resolve(String apiKey) {
        if (!StringUtils.hasText(apiKey)) {
            return Optional.empty();
        }
        return authTokenRepository.findByTokenValue(apiKey)
                .map(token -> new ResolvedToken(token.getId(), token.getProjectId(), token.getName()));
    }

    @CacheEvict(cacheNames = "authTokens", allEntries = true)
    @Transactional
    public AuthToken createGeneratedToken(UUID projectId) {
        AuthToken authToken = new AuthToken();
        authToken.setProjectId(projectId);
        authToken.setName("default");
        authToken.setTokenValue(UUID.randomUUID().toString());
        return authTokenRepository.save(authToken);
    }

    @CacheEvict(cacheNames = "authTokens", allEntries = true)
    @Transactional
    public AuthToken createTokenWithValue(UUID projectId, String name, String tokenValue) {
        if (!StringUtils.hasText(tokenValue)) {
            throw new ValidationException("API key must not be blank.");
        }
        if (authTokenRepository.existsByTokenValue(tokenValue)) {
            throw new ConflictException("API key already exists.");
        }
        AuthToken authToken = new AuthToken();
        authToken.setProjectId(projectId);
        authToken.setName(name);
        authToken.setTokenValue(tokenValue);
        return authTokenRepository.save(authToken);
    }

    @CacheEvict(cacheNames = "authTokens", allEntries = true)
    @Transactional
    public AuthTokenResponse updateToken(UUID projectId, UpdateAuthRequest request) {
        AuthToken authToken = authTokenRepository.findByProjectId(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Auth token not found for project: " + projectId));

        String newValue = request.value().trim();
        Optional<AuthToken> tokenWithValue = authTokenRepository.findByTokenValue(newValue);
        if (tokenWithValue.isPresent() && !tokenWithValue.get().getId().equals(authToken.getId())) {
            throw new ConflictException("API key is already in use.");
        }

        authToken.setName(request.name().trim());
        authToken.setTokenValue(newValue);
        return AuthTokenResponse.from(authTokenRepository.save(authToken));
    }

    @Transactional(readOnly = true)
    public boolean projectHasToken(UUID projectId) {
        return authTokenRepository.findByProjectId(projectId).isPresent();
    }

    public record ResolvedToken(UUID id, UUID projectId, String name) {
    }
}
