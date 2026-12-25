package com.awp.application;

import com.awp.audit.WorkflowActionEventRepository;
import com.awp.documents.DocumentService;
import com.awp.workflow.MockWorkflowCaseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApplicationControllerTest {
    @Test
    void getAddsDocumentAndRequirementDetailsToApplicationResponse() {
        var applications = mock(ApplicationService.class);
        var documents = mock(DocumentService.class);
        var application = new PlatformApplication("CORPORATE_ONBOARDING", "MOCK",
                Map.of("companyName", "ABC Holdings"), Map.of(), "employee", null, null);
        when(applications.get(application.getId())).thenReturn(application);
        when(applications.fields(application)).thenReturn(application.getFields());
        when(applications.fieldProvenance(application)).thenReturn(application.getFieldProvenance());
        when(applications.missingRequiredFields(application)).thenReturn(List.of("registrationNumber"));
        when(applications.missingRequiredDocuments(application)).thenReturn(List.of("COMPANY_REGISTRATION"));
        when(documents.listForApplication(application.getId())).thenReturn(List.of());

        var controller = new ApplicationController(applications, mock(MockWorkflowCaseRepository.class),
                documents, mock(WorkflowActionEventRepository.class));

        var employee = new UsernamePasswordAuthenticationToken("employee", "x", List.of());
        Map<String, Object> response = controller.get(application.getId(), employee);

        assertNotNull(response);
        assertEquals(List.of("registrationNumber"), response.get("missingRequiredFields"));
        assertEquals(List.of("COMPANY_REGISTRATION"), response.get("missingRequiredDocuments"));
        assertEquals(List.of(), response.get("documents"));
    }
}
