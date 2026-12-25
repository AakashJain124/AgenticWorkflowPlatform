package com.awp.tools;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class RestToolPolicyTest {
    @Test
    void allowsOnlyExactConfiguredHostsAndRejectsCredentialOrQueryEndpoints() {
        var policy = new RestToolPolicy("trusted.example,api.example");

        assertEquals("api.example", policy.requireAllowedEndpoint("https://api.example/v1/search").getHost());
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> policy.requireAllowedEndpoint("https://untrusted.example/data")).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> policy.parseEndpoint("https://user:secret@trusted.example/data"))
                .getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> policy.parseEndpoint("https://trusted.example/data?token=secret"))
                .getStatusCode().value());
    }
}
