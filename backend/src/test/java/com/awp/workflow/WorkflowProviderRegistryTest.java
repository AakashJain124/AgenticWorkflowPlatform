package com.awp.workflow;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class WorkflowProviderRegistryTest {
    @Test
    void resolvesMockProviderWithoutProcessSpecificAgentLogic() {
        WorkflowProvider mock = new MockWorkflowProvider(null, null);
        WorkflowProviderRegistry registry = new WorkflowProviderRegistry(List.of(mock));
        assertSame(mock, registry.resolve("MOCK"));
        assertThrows(ResponseStatusException.class, () -> registry.resolve("UNKNOWN"));
    }
}
