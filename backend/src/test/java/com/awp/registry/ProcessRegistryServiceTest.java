package com.awp.registry;

import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProcessRegistryServiceTest {
    @Test
    void returnsDefinitionFromRegistryMetadata() {
        var repository = mock(ProcessDefinitionRepository.class);
        var definition = new ProcessDefinition("LOAN_APPLICATION", "Loan application", "Prepare a loan", "MOCK",
                Map.of("processId", "LOAN_APPLICATION", "requiredFields", java.util.List.of(
                        Map.of("name", "applicantName", "type", "string"))));
        when(repository.findById("LOAN_APPLICATION")).thenReturn(Optional.of(definition));
        when(repository.findAll()).thenReturn(List.of(definition));
        var service = new ProcessRegistryService(repository);
        assertEquals("LOAN_APPLICATION", service.get("LOAN_APPLICATION").get("processId"));
        assertEquals("Loan application", service.list().getFirst().get("name"));
    }
}
