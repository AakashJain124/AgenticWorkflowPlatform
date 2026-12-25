package com.awp.agent;

import com.awp.common.Json;
import com.awp.execution.AgentActivityService;
import com.awp.execution.AgentRunContext;
import com.awp.registry.ProcessDefinition;
import com.awp.registry.ProcessDefinitionRepository;
import com.awp.registry.ToolDefinition;
import com.awp.registry.ToolDefinitionRepository;
import com.awp.tools.ToolExecutionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AgentToolCallbackFactoryTest {
    @Test
    void onlyExposesEnabledToolsAndStopsAfterFiveCalls() {
        var processes = mock(ProcessDefinitionRepository.class);
        var tools = mock(ToolDefinitionRepository.class);
        var execution = mock(ToolExecutionService.class);
        var activity = mock(AgentActivityService.class);
        var json = new Json(new ObjectMapper());
        var tool = new ToolDefinition("CUSTOMER_SEARCH", "Customer search", "Search customers",
                "MOCK_API", Map.of("permission", "CUSTOMER_READ",
                "inputSchema", Map.of("query", "string"),
                "outputSchema", Map.of("matches", "array")));
        when(processes.findById("CORPORATE_ONBOARDING")).thenReturn(Optional.of(new ProcessDefinition(
                "CORPORATE_ONBOARDING", "Corporate onboarding", "Prepare a corporate application",
                "MOCK", Map.of("enabledTools", List.of("CUSTOMER_SEARCH")))));
        when(tools.findById("CUSTOMER_SEARCH")).thenReturn(Optional.of(tool));
        when(execution.execute(eq("CUSTOMER_SEARCH"), anyMap(), any(), any(AgentRunContext.class), anyInt()))
                .thenReturn(Map.of("executionStatus", "SUCCEEDED", "result", Map.of("matches", List.of())));
        var actor = new UsernamePasswordAuthenticationToken("employee", "x",
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        var run = new AgentRunContext("run-1", "conversation-1", "employee");
        var factory = new AgentToolCallbackFactory(processes, tools, execution, activity, json);

        var callbacks = factory.forProcess("CORPORATE_ONBOARDING", run, actor);
        assertEquals(List.of("CUSTOMER_SEARCH"), callbacks.stream()
                .map(callback -> callback.getToolDefinition().name()).toList());
        for (int i = 0; i < 5; i++) callbacks.get(0).call("{\"query\":\"Acme\"}");
        assertThrows(ResponseStatusException.class, () -> callbacks.get(0).call("{\"query\":\"Acme\"}"));
        verify(execution, times(5)).execute(eq("CUSTOMER_SEARCH"), anyMap(), eq(actor),
                eq(run), anyInt());
        verify(activity).record(eq(run), eq("TOOL_LIMIT_REACHED"), eq("FAILED"), anyString(),
                anyMap(), eq("CUSTOMER_SEARCH"), eq(6));
    }
}
