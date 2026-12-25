package com.subos.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.subos.auth.dto.AuthDtos.AuthResponse;
import com.subos.auth.dto.AuthDtos.LoginRequest;
import com.subos.auth.dto.AuthDtos.SignupRequest;
import com.subos.auth.repository.UserAccountRepository;
import com.subos.common.exception.ConflictException;
import com.subos.common.exception.UnauthenticatedException;
import com.subos.common.security.JwtService;
import com.subos.config.AppProperties;
import com.subos.entity.AuthToken;
import com.subos.entity.Project;
import com.subos.entity.UserAccount;
import com.subos.project.repository.ProjectRepository;

class UserAuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String JWT_SECRET = "test-jwt-secret-with-at-least-32-bytes!!";

    private UserAccountRepository userAccountRepository;
    private ProjectRepository projectRepository;
    private AuthTokenService authTokenService;
    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private UserAuthService userAuthService;

    @BeforeEach
    void setUp() {
        userAccountRepository = mock(UserAccountRepository.class);
        projectRepository = mock(ProjectRepository.class);
        authTokenService = mock(AuthTokenService.class);
        passwordEncoder = new BCryptPasswordEncoder(4);
        AppProperties properties = new AppProperties(
                new AppProperties.Security("X-API-Key", "X-Project-Id", JWT_SECRET, Duration.ofHours(1)),
                null,
                null,
                null,
                null,
                null
        );
        jwtService = new JwtService(
                properties,
                new ObjectMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
        userAuthService = new UserAuthService(
                userAccountRepository,
                projectRepository,
                authTokenService,
                passwordEncoder,
                jwtService
        );
    }

    @Test
    void signupHashesPasswordAndReturnsJwtAndApiKey() {
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(userAccountRepository.existsByEmail("owner@example.com")).thenReturn(false);
        when(projectRepository.existsByName("owner")).thenReturn(false);
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> {
            Project input = invocation.getArgument(0);
            Project saved = mock(Project.class);
            when(saved.getId()).thenReturn(projectId);
            when(saved.getName()).thenReturn(input.getName());
            return saved;
        });
        AuthToken authToken = mock(AuthToken.class);
        when(authToken.getTokenValue()).thenReturn("generated-api-key");
        when(authTokenService.createGeneratedToken(projectId)).thenReturn(authToken);
        when(userAccountRepository.save(any(UserAccount.class))).thenAnswer(invocation -> {
            UserAccount input = invocation.getArgument(0);
            UserAccount saved = mock(UserAccount.class);
            when(saved.getId()).thenReturn(userId);
            when(saved.getProjectId()).thenReturn(input.getProjectId());
            when(saved.getEmail()).thenReturn(input.getEmail());
            when(saved.getFullName()).thenReturn(input.getFullName());
            when(saved.getRole()).thenReturn(input.getRole());
            return saved;
        });

        AuthResponse response = userAuthService.signup(new SignupRequest(
                " Owner@Example.com ",
                "StrongPass123!",
                null,
                null
        ));

        assertEquals(userId, response.userId());
        assertEquals("owner@example.com", response.email());
        assertEquals("owner", response.fullName());
        assertEquals(projectId, response.projectId());
        assertEquals("owner", response.projectName());
        assertEquals("Bearer", response.tokenType());
        assertEquals("generated-api-key", response.apiKey());
        assertNotNull(response.accessToken());

        ArgumentCaptor<UserAccount> userCaptor = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountRepository).save(userCaptor.capture());
        UserAccount savedUser = userCaptor.getValue();
        assertNotEquals("StrongPass123!", savedUser.getPasswordHash());
        assertTrue(savedUser.getPasswordHash().startsWith("$2"));
        assertTrue(passwordEncoder.matches("StrongPass123!", savedUser.getPasswordHash()));
        assertEquals("owner@example.com", savedUser.getEmail());
        assertEquals("OWNER", savedUser.getRole());
        assertTrue(savedUser.isActive());
        verify(authTokenService).createGeneratedToken(projectId);

        JwtService.AccessTokenClaims claims = jwtService.parse(response.accessToken()).orElseThrow();
        assertEquals(userId, claims.userId());
        assertEquals(projectId, claims.projectId());
        assertEquals("owner@example.com", claims.email());
    }

    @Test
    void signupRejectsDuplicateEmail() {
        when(userAccountRepository.existsByEmail("owner@example.com")).thenReturn(true);

        assertThrows(
                ConflictException.class,
                () -> userAuthService.signup(new SignupRequest(
                        "owner@example.com",
                        "StrongPass123!",
                        "Owner",
                        null
                ))
        );
        verify(projectRepository, never()).save(any());
        verify(userAccountRepository, never()).save(any());
    }

    @Test
    void signupRejectsTakenExplicitProjectName() {
        when(userAccountRepository.existsByEmail("owner@example.com")).thenReturn(false);
        when(projectRepository.existsByName("Taken")).thenReturn(true);

        assertThrows(
                ConflictException.class,
                () -> userAuthService.signup(new SignupRequest(
                        "owner@example.com",
                        "StrongPass123!",
                        "Owner",
                        "Taken"
                ))
        );
        verify(projectRepository, never()).save(any());
    }

    @Test
    void loginReturnsJwtWithoutApiKey() {
        String email = "owner@example.com";
        String password = "StrongPass123!";
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserAccount user = mock(UserAccount.class);
        when(user.isActive()).thenReturn(true);
        when(user.getPasswordHash()).thenReturn(passwordEncoder.encode(password));
        when(user.getId()).thenReturn(userId);
        when(user.getProjectId()).thenReturn(projectId);
        when(user.getEmail()).thenReturn(email);
        when(user.getFullName()).thenReturn("Owner");
        when(user.getRole()).thenReturn("OWNER");
        when(userAccountRepository.findByEmail(email)).thenReturn(Optional.of(user));
        Project project = mock(Project.class);
        when(project.getId()).thenReturn(projectId);
        when(project.getName()).thenReturn("owner-project");
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        AuthResponse response = userAuthService.login(new LoginRequest("Owner@Example.com", password));

        assertEquals(userId, response.userId());
        assertEquals(projectId, response.projectId());
        assertEquals("owner-project", response.projectName());
        assertNull(response.apiKey());
        JwtService.AccessTokenClaims claims = jwtService.parse(response.accessToken()).orElseThrow();
        assertEquals(userId, claims.userId());
        assertEquals(projectId, claims.projectId());
        assertEquals("OWNER", claims.role());
    }

    @Test
    void loginRejectsInvalidPassword() {
        String email = "owner@example.com";
        UserAccount user = mock(UserAccount.class);
        when(user.isActive()).thenReturn(true);
        when(user.getPasswordHash()).thenReturn(passwordEncoder.encode("StrongPass123!"));
        when(userAccountRepository.findByEmail(email)).thenReturn(Optional.of(user));

        assertThrows(
                UnauthenticatedException.class,
                () -> userAuthService.login(new LoginRequest(email, "WrongPass123!"))
        );
        verify(projectRepository, never()).findById(any());
    }

    @Test
    void loginRejectsUnknownEmail() {
        when(userAccountRepository.findByEmail(anyString())).thenReturn(Optional.empty());

        assertThrows(
                UnauthenticatedException.class,
                () -> userAuthService.login(new LoginRequest("missing@example.com", "StrongPass123!"))
        );
    }
}
