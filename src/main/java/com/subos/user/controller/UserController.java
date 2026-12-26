package com.subos.user.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.subos.common.api.PageResponse;
import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;
import com.subos.user.dto.UserDtos.CreateUserRequest;
import com.subos.user.dto.UserDtos.UserResponse;
import com.subos.user.dto.UserDtos.UpdateUserRequest;

import jakarta.validation.Valid;
import com.subos.user.service.UserService;

@AuthenticatedApi
@RestController
@RequestMapping("/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<UserResponse> create(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody CreateUserRequest request
    ) {
        UserResponse response = userService.create(principal.projectId(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/users/{externalId}")
                .buildAndExpand(response.externalId())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public PageResponse<UserResponse> list(
            @AuthenticationPrincipal ApiPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return userService.list(principal.projectId(), search, offset, limit);
    }

    @GetMapping("/{externalId}")
    public UserResponse get(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId
    ) {
        return userService.get(principal.projectId(), externalId);
    }

    @PutMapping("/{externalId}")
    public UserResponse update(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @Valid @RequestBody UpdateUserRequest request
    ) {
        return userService.update(principal.projectId(), externalId, request);
    }

    @DeleteMapping("/{externalId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId
    ) {
        userService.delete(principal.projectId(), externalId);
        return ResponseEntity.noContent().build();
    }
}
