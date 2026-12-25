package com.awp.tools;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.Collection;

@Service
public class ToolAuthorizationService {
    public void authorize(Authentication authentication, String permission) {
        if (authentication == null || !authentication.isAuthenticated())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required");
        Collection<?> authorities = authentication.getAuthorities();
        if (authorities.contains(new SimpleGrantedAuthority("ROLE_ADMIN"))) return;
        String role = permission.endsWith("_READ") ? "ROLE_EMPLOYEE" : "ROLE_ADMIN";
        if (!authorities.contains(new SimpleGrantedAuthority(role)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Required permission is missing: " + permission);
    }
}
