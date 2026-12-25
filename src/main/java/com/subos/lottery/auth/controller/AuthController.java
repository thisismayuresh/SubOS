package com.subos.lottery.auth.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.subos.lottery.common.api.ApiPaths;
import com.subos.lottery.auth.dto.AuthDtos.UpdateAuthRequest;
import com.subos.lottery.auth.dto.AuthDtos.UpdateAuthResponse;
import com.subos.lottery.common.security.ApiPrincipal;

import jakarta.validation.Valid;
import com.subos.lottery.auth.service.AuthTokenService;

@RestController
@RequestMapping(ApiPaths.V1 + "/auth")
public class AuthController {

    private final AuthTokenService authTokenService;

    public AuthController(AuthTokenService authTokenService) {
        this.authTokenService = authTokenService;
    }

    @PutMapping
    public UpdateAuthResponse updateAuthToken(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody UpdateAuthRequest request
    ) {
        authTokenService.updateToken(principal.projectId(), request);
        return new UpdateAuthResponse(request.name(), "Token updated successfully");
    }
}
