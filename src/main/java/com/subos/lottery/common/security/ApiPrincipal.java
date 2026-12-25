package com.subos.lottery.common.security;

import java.security.Principal;
import java.util.UUID;

public record ApiPrincipal(UUID projectId, UUID authTokenId) implements Principal {

    @Override
    public String getName() {
        return projectId.toString();
    }
}
