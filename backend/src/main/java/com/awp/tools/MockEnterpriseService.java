package com.awp.tools;

import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;

@Service
public class MockEnterpriseService {
    private final List<Map<String, String>> customers = List.of(
            Map.of("id", "CUS-1001", "name", "ABC Holdings", "type", "CORPORATE", "registrationNumber", "REG-123456"),
            Map.of("id", "CUS-1002", "name", "Northwind Trading", "type", "CORPORATE", "registrationNumber", "REG-981245"),
            Map.of("id", "CUS-2001", "name", "Jordan Lee", "type", "INDIVIDUAL", "registrationNumber", "ID-883921"));
    public Map<String, Object> searchCustomers(String query) {
        List<Map<String, String>> matches = customers.stream().filter(c ->
                c.get("name").toLowerCase().contains(query.toLowerCase())
                        || c.get("registrationNumber").equalsIgnoreCase(query)).toList();
        return Map.of("matches", matches);
    }
    public Map<String, Object> customer(String id) {
        return customers.stream().filter(c -> c.get("id").equals(id)).findFirst()
                .map(c -> Map.<String, Object>of("id", c.get("id"), "name", c.get("name"),
                        "type", c.get("type"), "registrationNumber", c.get("registrationNumber")))
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Customer not found"));
    }
    public Map<String, Object> lookupCompany(String registrationNumber) {
        return customers.stream().filter(c -> c.get("registrationNumber").equalsIgnoreCase(registrationNumber))
                .findFirst().map(c -> Map.<String, Object>of("found", true, "company", c))
                .orElse(Map.of("found", false, "registrationNumber", registrationNumber));
    }
}
