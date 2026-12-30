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

    @Test
    void describesEveryProviderIncludingOneThatGivesOnlyItsId() {
        @ProviderType("NEW_SYSTEM") class NewProvider extends PegaWorkflowProvider {}
        var listed = new WorkflowProviderRegistry(List.of(new PegaWorkflowProvider(), new NewProvider(),
                new MockWorkflowProvider(null, null))).list();
        assertEquals(List.of("MOCK", "NEW_SYSTEM", "PEGA"),
                listed.stream().map(WorkflowProviderRegistry.ProviderInfo::id).toList());
        assertEquals("NEW_SYSTEM", listed.get(1).name());
        assertFalse(listed.get(0).needsConnection());
        assertFalse(listed.get(2).ready());
    }
}
