package com.awp.application;

import com.awp.documents.DocumentRepository;
import com.awp.conversation.ConversationRepository;
import com.awp.registry.ProcessDefinition;
import com.awp.registry.ProcessDefinitionRepository;
import com.awp.workflow.WorkflowGateway;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ApplicationServiceTest {
    @Test
    void createsTypedDraftAndReportsMissingMetadataRequirements() {
        var apps = mock(ApplicationRepository.class);
        var processes = mock(ProcessDefinitionRepository.class);
        var docs = mock(DocumentRepository.class);
        var conversations = mock(ConversationRepository.class);
        var process = new ProcessDefinition("LOAN_APPLICATION", "Loan", "Loan process", "MOCK",
                Map.of("requiredFields", java.util.List.of(
                                Map.of("name", "applicantName", "type", "string"),
                                Map.of("name", "loanAmount", "type", "number"),
                                Map.of("name", "monthlyIncome", "type", "number")),
                        "optionalFields", java.util.List.of(),
                        "requiredDocuments", java.util.List.of("IDENTITY_DOCUMENT")));
        when(processes.findById("LOAN_APPLICATION")).thenReturn(Optional.of(process));
        when(apps.save(any())).thenAnswer(call -> call.getArgument(0));
        when(docs.findByApplicationId(any())).thenReturn(java.util.List.of());
        var service = new ApplicationService(apps, processes, mock(WorkflowGateway.class), docs, conversations);

        PlatformApplication draft = service.create("LOAN_APPLICATION",
                Map.of("applicantName", "Taylor", "loanAmount", "1250.50"), "employee", "request-1");
        assertEquals(0, new java.math.BigDecimal(service.fields(draft).get("loanAmount").toString())
                .compareTo(new java.math.BigDecimal("1250.50")));
        assertEquals(java.util.List.of("monthlyIncome"), service.missingRequiredFields(draft));
        assertEquals(java.util.List.of("IDENTITY_DOCUMENT"), service.missingRequiredDocuments(draft));
        assertEquals("UNVERIFIED", ((Map<?, ?>) service.fieldProvenance(draft).get("applicantName"))
                .get("verificationStatus"));
        assertThrows(ResponseStatusException.class, () -> service.create("LOAN_APPLICATION",
                Map.of("unknown", "value"), "employee", "request-2"));
    }

    @Test
    void updatesFieldsAndMarksChangedValuesAsUnverifiedEmployeeEdits() {
        var apps = mock(ApplicationRepository.class);
        var processes = mock(ProcessDefinitionRepository.class);
        var workflow = mock(WorkflowGateway.class);
        var docs = mock(DocumentRepository.class);
        var conversations = mock(ConversationRepository.class);
        var process = new ProcessDefinition("CORPORATE_ONBOARDING", "Corporate", "Description", "MOCK",
                Map.of("requiredFields", java.util.List.of(Map.of("name", "companyName", "type", "string")),
                        "optionalFields", java.util.List.of()));
        var app = new PlatformApplication("CORPORATE_ONBOARDING", "MOCK",
                Map.of("companyName", "Old name"), Map.of("companyName", Map.of(
                        "source", "EMPLOYEE_INPUT", "conversationId", "", "verificationStatus", "UNVERIFIED")),
                "employee", null, null);
        when(apps.findById(app.getId())).thenReturn(Optional.of(app));
        when(processes.findById("CORPORATE_ONBOARDING")).thenReturn(Optional.of(process));
        var service = new ApplicationService(apps, processes, workflow, docs, conversations);

        PlatformApplication updated = service.update(app.getId(), Map.of("companyName", "New name"));
        assertEquals("New name", service.fields(updated).get("companyName"));
        assertEquals("EMPLOYEE_EDIT",
                ((Map<?, ?>) service.fieldProvenance(updated).get("companyName")).get("source"));
        verifyNoInteractions(workflow);
    }
}
