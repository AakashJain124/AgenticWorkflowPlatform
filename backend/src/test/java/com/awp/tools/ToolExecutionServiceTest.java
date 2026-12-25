package com.awp.tools;

import com.awp.common.Json;
import com.awp.conversation.ConversationRepository;
import com.awp.execution.AgentActivityService;
import com.awp.execution.ToolExecutionRepository;
import com.awp.registry.ToolDefinition;
import com.awp.registry.ToolDefinitionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ToolExecutionServiceTest {
    @Test
    void executesRegisteredCustomerSearchAndLogsIt() {
        var definitions = mock(ToolDefinitionRepository.class);
        var executions = mock(ToolExecutionRepository.class);
        var enterprise = mock(MockEnterpriseService.class);
        var activity = mock(AgentActivityService.class);
        var conversations = mock(ConversationRepository.class);
        when(definitions.findById("CUSTOMER_SEARCH")).thenReturn(Optional.of(new ToolDefinition(
                "CUSTOMER_SEARCH", "Search customer", "Find customer", "MOCK_API",
                Map.of("permission", "CUSTOMER_READ", "inputSchema", Map.of("query", "string"),
                        "outputSchema", Map.of("matches", "array")))));
        when(enterprise.searchCustomers("ABC")).thenReturn(Map.of("matches", List.of(Map.of("id", "CUS-1"))));
        var employee = new UsernamePasswordAuthenticationToken("employee", "x",
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        var service = new ToolExecutionService(definitions, new ToolAuthorizationService(), executions,
                enterprise, new Json(new ObjectMapper()), activity, conversations, new RestToolPolicy(""));

        assertEquals("SUCCEEDED", service.execute("CUSTOMER_SEARCH", Map.of("query", "ABC"), employee)
                .get("executionStatus"));
        verify(executions).save(any());
        assertThrows(ResponseStatusException.class, () -> service.execute("CUSTOMER_SEARCH",
                Map.of("url", "http://untrusted"), employee));
    }

    @Test
    void rejectsRestCallsOutsideTheServerHostAllowlist() {
        var definitions = mock(ToolDefinitionRepository.class);
        var executions = mock(ToolExecutionRepository.class);
        var activity = mock(AgentActivityService.class);
        var conversations = mock(ConversationRepository.class);
        var enterprise = mock(MockEnterpriseService.class);
        when(definitions.findById("REST_LOOKUP")).thenReturn(Optional.of(new ToolDefinition(
                "REST_LOOKUP", "REST lookup", "Lookup an external record", "REST_API",
                Map.of("permission", "CUSTOMER_READ", "inputSchema", Map.of("query", "string"),
                        "outputSchema", Map.of("result", "object"), "endpoint", "https://untrusted.example/api",
                        "method", "GET"))));
        var employee = new UsernamePasswordAuthenticationToken("employee", "x",
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        var service = new ToolExecutionService(definitions, new ToolAuthorizationService(), executions,
                enterprise, new Json(new ObjectMapper()), activity, conversations, new RestToolPolicy(""));

        var error = assertThrows(ResponseStatusException.class, () ->
                service.execute("REST_LOOKUP", Map.of("query", "Acme"), employee));

        assertEquals(403, error.getStatusCode().value());
        verify(executions).save(any());
    }

    @Test
    void invokesAllowlistedRestToolWithValidatedQueryAndParsesJson() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/lookup", exchange -> {
            byte[] response = "{\"result\":\"found\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            try (var body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        server.start();
        try {
            var definitions = mock(ToolDefinitionRepository.class);
            var executions = mock(ToolExecutionRepository.class);
            var activity = mock(AgentActivityService.class);
            var conversations = mock(ConversationRepository.class);
            var enterprise = mock(MockEnterpriseService.class);
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/lookup";
            when(definitions.findById("REST_LOOKUP")).thenReturn(Optional.of(new ToolDefinition(
                    "REST_LOOKUP", "REST lookup", "Lookup an external record", "REST_API",
                    Map.of("permission", "CUSTOMER_READ", "inputSchema", Map.of("query", "string"),
                            "outputSchema", Map.of("result", "string"), "endpoint", endpoint, "method", "GET"))));
            var employee = new UsernamePasswordAuthenticationToken("employee", "x",
                    List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
            var service = new ToolExecutionService(definitions, new ToolAuthorizationService(), executions,
                    enterprise, new Json(new ObjectMapper()), activity, conversations,
                    new RestToolPolicy("127.0.0.1"));

            var result = service.execute("REST_LOOKUP", Map.of("query", "Acme Holdings"), employee);

            assertEquals("found", ((Map<?, ?>) result.get("result")).get("result"));
            verify(executions).save(any());
        } finally {
            server.stop(0);
        }
    }
}
