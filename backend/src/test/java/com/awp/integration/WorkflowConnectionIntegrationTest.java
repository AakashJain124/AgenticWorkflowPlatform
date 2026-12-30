package com.awp.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class WorkflowConnectionIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    private MockHttpServletRequestBuilder as(String user, MockHttpServletRequestBuilder request, String body) {
        return request.with(httpBasic(user, "demo")).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void storesConnectionsForAdminsAndLinksThemToAProcess() throws Exception {
        String connection = """
                {"connectionId":"PEGA_LENDING","name":"Pega Lending","providerType":"PEGA","environment":"TEST",
                 "baseUrl":"https://pega.example/prweb","testPath":"/api","authType":"NONE","authSettings":{}}""";
        mvc.perform(as("admin", get("/api/admin/providers"), "")).andExpect(jsonPath("$[?(@.id=='PEGA')].ready").value(false));
        mvc.perform(as("reviewer", post("/api/admin/connections"), connection)).andExpect(status().isForbidden());
        mvc.perform(as("admin", post("/api/admin/connections"), connection)).andExpect(status().isCreated());
        mvc.perform(as("admin", post("/api/admin/connections"), connection)).andExpect(status().isConflict());
        assertEquals("https://pega.example/prweb", jdbc.queryForObject(
                "SELECT configuration->>'baseUrl' FROM workflow_connections WHERE connection_id = 'PEGA_LENDING'", String.class));
        // The host is not approved in this test, so nothing is called. The failure is still recorded.
        mvc.perform(as("admin", post("/api/admin/connections/PEGA_LENDING/test"), "")).andExpect(status().isOk());
        mvc.perform(as("admin", get("/api/admin/connections"), "")).andExpect(jsonPath("$[0].name").value("Pega Lending"))
                .andExpect(jsonPath("$[0].lastTest.status").value("FAILED"))
                .andExpect(jsonPath("$[0].lastTestedAt").isNotEmpty());

        String process = """
                {"processId":"LINKED","name":"Linked","description":"Linked","workflowProvider":"%s","definition":{
                 "requiredFields":[],"requiredDocuments":[],"capabilities":[],"connectionId":"PEGA_LENDING"}}""";
        mvc.perform(as("admin", post("/api/admin/processes"), process.formatted("CAMUNDA"))).andExpect(status().isBadRequest());
        mvc.perform(as("admin", post("/api/admin/processes"), process.formatted("PEGA"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.connectionId").value("PEGA_LENDING"));
    }
}
