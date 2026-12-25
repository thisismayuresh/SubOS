package com.subos.auth.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.subos.auth.dto.AuthDtos.AuthResponse;
import com.subos.auth.dto.AuthDtos.LoginRequest;
import com.subos.auth.dto.AuthDtos.SignupRequest;
import com.subos.auth.dto.AuthDtos.UpdateAuthRequest;
import com.subos.auth.dto.AuthDtos.UpdateAuthResponse;
import com.subos.auth.service.AuthTokenService;
import com.subos.auth.service.UserAuthService;
import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthTokenService authTokenService;
    private final UserAuthService userAuthService;

    public AuthController(AuthTokenService authTokenService, UserAuthService userAuthService) {
        this.authTokenService = authTokenService;
        this.userAuthService = userAuthService;
    }

    @PostMapping("/signup")
    public ResponseEntity<AuthResponse> signup(@Valid @RequestBody SignupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userAuthService.signup(request));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return userAuthService.login(request);
    }

    @PutMapping
    @AuthenticatedApi
    public UpdateAuthResponse updateAuthToken(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody UpdateAuthRequest request
    ) {
        authTokenService.updateToken(principal.projectId(), request);
        return new UpdateAuthResponse(request.name(), "Token updated successfully");
    }
}
