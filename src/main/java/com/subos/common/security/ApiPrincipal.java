package com.subos.common.security;

import java.security.Principal;
import java.util.UUID;

public record ApiPrincipal(UUID projectId, UUID authTokenId, UUID userId) implements Principal {

    public ApiPrincipal(UUID projectId, UUID authTokenId) {
        this(projectId, authTokenId, null);
    }

    public boolean isUserAuthenticated() {
        return userId != null;
    }

    @Override
    public String getName() {
        return projectId.toString();
    }
}
