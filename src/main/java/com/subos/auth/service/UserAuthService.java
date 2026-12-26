package com.subos.auth.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.subos.auth.dto.AuthDtos.AuthResponse;
import com.subos.auth.dto.AuthDtos.LoginRequest;
import com.subos.auth.dto.AuthDtos.SignupRequest;
import com.subos.auth.repository.UserAccountRepository;
import com.subos.common.exception.ConflictException;
import com.subos.common.exception.UnauthenticatedException;
import com.subos.common.exception.ValidationException;
import com.subos.common.security.JwtService;
import com.subos.entity.AuthToken;
import com.subos.entity.Project;
import com.subos.entity.UserAccount;
import com.subos.project.repository.ProjectRepository;

@Service
public class UserAuthService {

    private static final String TOKEN_TYPE = "Bearer";
    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;
    private static final int MAX_NAME_LENGTH = 120;
    private static final int MAX_PROJECT_SLUG_LENGTH = 100;

    private final UserAccountRepository userAccountRepository;
    private final ProjectRepository projectRepository;
    private final AuthTokenService authTokenService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public UserAuthService(
            UserAccountRepository userAccountRepository,
            ProjectRepository projectRepository,
            AuthTokenService authTokenService,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userAccountRepository = userAccountRepository;
        this.projectRepository = projectRepository;
        this.authTokenService = authTokenService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse signup(SignupRequest request) {
        String email = normalizeEmail(request.email());
        if (userAccountRepository.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists.");
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new ValidationException("Password must not exceed 72 bytes.");
        }

        String projectName = resolveProjectName(request.projectName(), email, request.fullName());
        Project project = new Project();
        project.setName(projectName);
        project.setLegalEntityCountry("US");
        project.setCurrency("USD");
        Project savedProject = projectRepository.save(project);

        AuthToken authToken = authTokenService.createGeneratedToken(savedProject.getId());

        UserAccount user = new UserAccount();
        user.setProjectId(savedProject.getId());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(resolveFullName(request.fullName(), email));
        user.setRole("OWNER");
        user.setActive(true);
        UserAccount savedUser = userAccountRepository.save(user);

        JwtService.IssuedToken issuedToken = jwtService.createAccessToken(
                savedUser.getId(),
                savedProject.getId(),
                savedUser.getEmail(),
                savedUser.getRole()
        );
        return new AuthResponse(
                issuedToken.value(),
                TOKEN_TYPE,
                issuedToken.expiresAt(),
                savedUser.getId(),
                savedUser.getEmail(),
                savedUser.getFullName(),
                savedProject.getId(),
                savedProject.getName(),
                savedUser.getRole(),
                authToken.getTokenValue()
        );
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        String rawPassword = request.password();
        UserAccount user = userAccountRepository.findByEmail(email)
                .filter(UserAccount::isActive)
                .filter(candidate -> passwordMatches(rawPassword, candidate.getPasswordHash()))
                .orElseThrow(() -> new UnauthenticatedException("Invalid email or password."));
        Project project = projectRepository.findById(user.getProjectId())
                .orElseThrow(() -> new UnauthenticatedException("Invalid email or password."));

        JwtService.IssuedToken issuedToken = jwtService.createAccessToken(
                user.getId(),
                project.getId(),
                user.getEmail(),
                user.getRole()
        );
        return new AuthResponse(
                issuedToken.value(),
                TOKEN_TYPE,
                issuedToken.expiresAt(),
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                project.getId(),
                project.getName(),
                user.getRole(),
                null
        );
    }

    private boolean passwordMatches(String rawPassword, String passwordHash) {
        if (rawPassword == null || rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            return false;
        }
        return passwordEncoder.matches(rawPassword, passwordHash);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String resolveProjectName(String requestedName, String email, String fullName) {
        if (StringUtils.hasText(requestedName)) {
            String name = requestedName.trim();
            if (projectRepository.existsByName(name)) {
                throw new ConflictException("Project name already exists: " + name);
            }
            return name;
        }

        String source = StringUtils.hasText(fullName) ? fullName : emailLocalPart(email);
        String baseName = slugify(source);
        if (!projectRepository.existsByName(baseName)) {
            return baseName;
        }
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return baseName + "-" + suffix;
    }

    private String slugify(String raw) {
        String normalized = raw.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (normalized.isEmpty()) {
            return "project";
        }
        return normalized.length() > MAX_PROJECT_SLUG_LENGTH
                ? normalized.substring(0, MAX_PROJECT_SLUG_LENGTH)
                : normalized;
    }

    private String resolveFullName(String fullName, String email) {
        String candidate = StringUtils.hasText(fullName) ? fullName.trim() : emailLocalPart(email);
        if (candidate.length() > MAX_NAME_LENGTH) {
            return candidate.substring(0, MAX_NAME_LENGTH);
        }
        return candidate;
    }

    private String emailLocalPart(String email) {
        int separatorIndex = email.indexOf('@');
        return separatorIndex > 0 ? email.substring(0, separatorIndex) : "user";
    }
}
