package com.awp.tools;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ToolAuthorizationServiceTest {
    private final ToolAuthorizationService authorization = new ToolAuthorizationService();
    @Test
    void employeeMayReadButCannotUseAdminPermission() {
        var employee = new UsernamePasswordAuthenticationToken("employee", "x",
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        assertDoesNotThrow(() -> authorization.authorize(employee, "CUSTOMER_READ"));
        assertThrows(ResponseStatusException.class, () -> authorization.authorize(employee, "CONFIG_WRITE"));
    }
}
