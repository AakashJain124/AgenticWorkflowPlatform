package com.awp.tools;

import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/mock")
public class MockEnterpriseController {
    private final MockEnterpriseService enterprise;
    public MockEnterpriseController(MockEnterpriseService enterprise) { this.enterprise = enterprise; }
    @GetMapping("/customers/search")
    @PreAuthorize("hasAnyRole('EMPLOYEE','REVIEWER','ADMIN')")
    public Map<String, Object> search(@RequestParam(defaultValue = "") String query, Authentication auth) {
        return enterprise.searchCustomers(query);
    }
    @GetMapping("/customers/{id}")
    @PreAuthorize("hasAnyRole('EMPLOYEE','REVIEWER','ADMIN')")
    public Map<String, Object> customer(@PathVariable String id) { return enterprise.customer(id); }
    @GetMapping("/companies/{registrationNumber}")
    @PreAuthorize("hasAnyRole('EMPLOYEE','REVIEWER','ADMIN')")
    public Map<String, Object> company(@PathVariable String registrationNumber) {
        return enterprise.lookupCompany(registrationNumber);
    }
}
