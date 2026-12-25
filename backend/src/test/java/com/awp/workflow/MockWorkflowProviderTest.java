package com.awp.workflow;

import com.awp.audit.WorkflowActionEventRepository;
import com.awp.audit.WorkflowActionEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MockWorkflowProviderTest {
    private MockWorkflowCaseRepository cases;
    private WorkflowActionEventRepository events;
    private MockWorkflowProvider provider;

    @BeforeEach
    void setUp() {
        cases = mock(MockWorkflowCaseRepository.class);
        events = mock(WorkflowActionEventRepository.class);
        provider = new MockWorkflowProvider(cases, events);
    }

    @Test
    void createsCaseAndAllowsEmployeeSubmissionThenReviewerDecision() {
        when(cases.save(any())).thenAnswer(call -> call.getArgument(0));
        var created = provider.createApplication(new WorkflowProvider.CreateApplicationCommand(
                "CORPORATE_ONBOARDING", "app-1", Map.of("companyName", "Example Ltd")));
        assertEquals("DRAFT", created.status());
        MockWorkflowCase entity = new MockWorkflowCase("app-1", "CORPORATE_ONBOARDING", Map.of("companyName", "Example Ltd"));
        when(cases.findById("app-1")).thenReturn(Optional.of(entity));
        when(events.findByIdempotencyKey(any())).thenReturn(Optional.empty());

        var submitted = provider.executeAction(new WorkflowProvider.ExecuteActionCommand(
                "app-1", "SUBMIT_FOR_REVIEW", "employee", "EMPLOYEE", "key-1"));
        assertEquals("READY_FOR_REVIEW", submitted.status());
        var started = provider.executeAction(new WorkflowProvider.ExecuteActionCommand(
                "app-1", "START_REVIEW", "reviewer", "REVIEWER", "key-2"));
        assertEquals("UNDER_REVIEW", started.status());
        var approved = provider.executeAction(new WorkflowProvider.ExecuteActionCommand(
                "app-1", "APPROVE", "reviewer", "REVIEWER", "key-3"));
        assertEquals("APPROVED", approved.status());
        verify(events, times(3)).save(any());
    }

    @Test
    void employeeCannotApproveAndStaleActionsAreRejected() {
        MockWorkflowCase entity = new MockWorkflowCase("app-1", "LOAN_APPLICATION", Map.of());
        when(cases.findById("app-1")).thenReturn(Optional.of(entity));
        when(events.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        assertThrows(ResponseStatusException.class, () -> provider.executeAction(
                new WorkflowProvider.ExecuteActionCommand("app-1", "APPROVE", "employee", "EMPLOYEE", "key")));
        assertThrows(ResponseStatusException.class, () -> provider.executeAction(
                new WorkflowProvider.ExecuteActionCommand("app-1", "START_REVIEW", "reviewer", "REVIEWER", "key")));
        assertEquals("DRAFT", entity.getStatus());
    }

    @Test
    void duplicateIdempotencyKeyReturnsOriginalWorkflowResult() {
        when(events.findByIdempotencyKey("submit-key")).thenReturn(Optional.of(
                new WorkflowActionEvent("app-1", "SUBMIT_FOR_REVIEW", "employee", "DRAFT",
                        "READY_FOR_REVIEW", "submit-key")));
        var result = provider.executeAction(new WorkflowProvider.ExecuteActionCommand(
                "app-1", "SUBMIT_FOR_REVIEW", "employee", "EMPLOYEE", "submit-key"));
        assertEquals("READY_FOR_REVIEW", result.status());
        verifyNoInteractions(cases);
    }
}
