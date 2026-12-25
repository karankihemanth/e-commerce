package com.banglestore.banglestorebackend.security;

import java.security.Principal;

public record AuthenticatedPrincipal(
        String id,
        String name,
        String type
) implements Principal {

    @Override
    public String getName() {
        return id;
    }

    public boolean isAdmin() {
        return "ADMIN".equals(type);
    }

    public boolean isCustomer() {
        return "CUSTOMER".equals(type);
    }
}
