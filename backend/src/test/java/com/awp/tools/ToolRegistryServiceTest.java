package com.awp.tools;

import com.awp.registry.ToolDefinition;
import com.awp.registry.ToolDefinitionRepository;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ToolRegistryServiceTest {
    @Test
    void listsRegisteredToolSchemasWithoutProviderSecrets() {
        var repository = mock(ToolDefinitionRepository.class);
        when(repository.findAll()).thenReturn(List.of(new ToolDefinition("CUSTOMER_SEARCH", "Search customer",
                "Find customers", "MOCK_API", Map.of("permission", "CUSTOMER_READ",
                "inputSchema", Map.of("query", "string")))));
        var listed = new ToolRegistryService(repository).list().getFirst();
        assertEquals("CUSTOMER_SEARCH", listed.get("toolId"));
        assertEquals("CUSTOMER_READ", listed.get("permission"));
        assertFalse(listed.containsKey("apiKey"));
    }
}
