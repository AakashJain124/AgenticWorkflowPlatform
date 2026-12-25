package com.awp.application;

import com.awp.documents.DocumentService;
import com.awp.audit.WorkflowActionEventRepository;
import com.awp.workflow.MockWorkflowCaseRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasAnyRole('EMPLOYEE','REVIEWER','ADMIN')")
public class ApplicationController {
    private final ApplicationService applications;
    private final MockWorkflowCaseRepository mockCases;
    private final DocumentService documents;
    private final WorkflowActionEventRepository actionEvents;
    public ApplicationController(ApplicationService applications,
                                  MockWorkflowCaseRepository mockCases, DocumentService documents,
                                  WorkflowActionEventRepository actionEvents) {
        this.applications = applications;
        this.mockCases = mockCases; this.documents = documents; this.actionEvents = actionEvents;
    }
    @GetMapping("/applications")
    public Object list(Authentication auth) {
        return applications.list().stream().filter(a -> canRead(a, auth))
                .map(a -> response(a)).toList();
    }
    @PostMapping("/applications")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public Map<String, Object> create(@Valid @RequestBody CreateRequest request,
                                      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                      Authentication auth) {
        return response(applications.create(request.processId(), request.fields(), auth.getName(), idempotencyKey,
                request.conversationId()));
    }
    @GetMapping("/applications/{id}")
    public Map<String, Object> get(@PathVariable String id, Authentication auth) {
        PlatformApplication app = applications.get(id); requireRead(app, auth);
        Map<String, Object> result = new java.util.LinkedHashMap<>(response(app));
        result.put("missingRequiredFields", applications.missingRequiredFields(app));
        result.put("missingRequiredDocuments", applications.missingRequiredDocuments(app));
        result.put("documents", documents.listForApplication(id));
        return result;
    }
    @PatchMapping("/applications/{id}")
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public Map<String, Object> update(@PathVariable String id, @RequestBody Map<String, Object> fields,
                                      Authentication auth) {
        PlatformApplication app = applications.get(id); requireOwner(app, auth);
        return response(applications.update(id, fields));
    }
    @GetMapping("/applications/{id}/actions")
    public Object actions(@PathVariable String id, Authentication auth) {
        PlatformApplication app = applications.get(id); requireRead(app, auth);
        return applications.actions(app);
    }
    @GetMapping("/applications/{id}/history")
    public Object history(@PathVariable String id, Authentication auth) {
        PlatformApplication app = applications.get(id); requireRead(app, auth);
        return actionEvents.findByApplicationIdOrderByOccurredAtAsc(id).stream().map(event -> Map.of(
                "action", event.getAction(), "actor", event.getActor(), "fromStatus", event.getFromStatus(),
                "toStatus", event.getToStatus(), "occurredAt", event.getOccurredAt())).toList();
    }
    @PostMapping("/applications/{id}/review-actions")
    @PreAuthorize("hasAnyRole('REVIEWER','ADMIN')")
    public Object reviewAction(@PathVariable String id, @Valid @RequestBody ReviewAction request, Authentication auth) {
        String role = hasRole(auth, "ROLE_ADMIN") ? "ADMIN" : "REVIEWER";
        return applications.reviewerAction(id, request.action(), auth.getName(), role);
    }
    @GetMapping("/mock/workflow/applications/{id}")
    @PreAuthorize("hasAnyRole('REVIEWER','ADMIN')")
    public Object inspectMockCase(@PathVariable String id) { return mockCases.findById(id).orElseThrow(
            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workflow case not found")); }
    private Map<String, Object> response(PlatformApplication app) {
        return Map.ofEntries(
                Map.entry("id", app.getId()), Map.entry("processId", app.getProcessId()),
                Map.entry("provider", app.getProvider()), Map.entry("status", app.getStatus()),
                Map.entry("fields", applications.fields(app)),
                Map.entry("fieldProvenance", applications.fieldProvenance(app)),
                Map.entry("conversationId", app.getConversationId() == null ? "" : app.getConversationId()),
                Map.entry("externalReference", app.getExternalReference() == null ? "" : app.getExternalReference()),
                Map.entry("createdBy", app.getCreatedBy()), Map.entry("createdAt", app.getCreatedAt()),
                Map.entry("updatedAt", app.getUpdatedAt()));
    }
    private boolean canRead(PlatformApplication app, Authentication auth) {
        return app.getCreatedBy().equals(auth.getName()) || hasRole(auth, "ROLE_REVIEWER") || hasRole(auth, "ROLE_ADMIN");
    }
    private void requireRead(PlatformApplication app, Authentication auth) {
        if (!canRead(app, auth)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Application access denied");
    }
    private void requireOwner(PlatformApplication app, Authentication auth) {
        if (!app.getCreatedBy().equals(auth.getName()) && !hasRole(auth, "ROLE_ADMIN"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the application owner may update it");
    }
    private boolean hasRole(Authentication auth, String role) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(role));
    }
    public record CreateRequest(@NotBlank String processId, Map<String, Object> fields, String conversationId) {}
    public record ReviewAction(@NotBlank String action) {}
}
