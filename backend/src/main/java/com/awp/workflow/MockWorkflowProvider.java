package com.awp.workflow;

import com.awp.audit.WorkflowActionEvent;
import com.awp.audit.WorkflowActionEventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Component
@ProviderType(value = "MOCK", name = "Mock workflow", description = "Built in, for demos.", needsConnection = false)
public class MockWorkflowProvider implements WorkflowProvider {
    private final MockWorkflowCaseRepository cases;
    private final WorkflowActionEventRepository events;
    public MockWorkflowProvider(MockWorkflowCaseRepository cases, WorkflowActionEventRepository events) {
        this.cases = cases; this.events = events;
    }

    @Override @Transactional
    public ApplicationReference createApplication(CreateApplicationCommand command) {
        MockWorkflowCase result = cases.save(new MockWorkflowCase(command.applicationId(), command.processId(), command.fields()));
        return new ApplicationReference(result.getId(), result.getStatus());
    }
    @Override @Transactional(readOnly = true)
    public ApplicationDetails getApplication(String applicationId) {
        MockWorkflowCase c = find(applicationId);
        return new ApplicationDetails(c.getId(), c.getProcessId(), c.getStatus(), c.getFields());
    }
    @Override @Transactional
    public UpdateResult updateApplication(UpdateApplicationCommand command) {
        MockWorkflowCase c = find(command.applicationId());
        if (!List.of("DRAFT", "DATA_COLLECTION", "MORE_INFORMATION_REQUIRED").contains(c.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Application fields cannot be changed in " + c.getStatus());
        c.update(command.fields());
        return new UpdateResult(c.getId(), c.getStatus());
    }
    @Override @Transactional(readOnly = true)
    public List<AvailableAction> getAvailableActions(String applicationId) {
        String status = find(applicationId).getStatus();
        return switch (status) {
            case "DRAFT", "DATA_COLLECTION" -> List.of(new AvailableAction("SUBMIT_FOR_REVIEW", "Submit for review", false));
            case "READY_FOR_REVIEW" -> List.of(new AvailableAction("START_REVIEW", "Start review", true));
            case "UNDER_REVIEW" -> List.of(new AvailableAction("APPROVE", "Approve", true),
                    new AvailableAction("REJECT", "Reject", true),
                    new AvailableAction("REQUEST_INFORMATION", "Request more information", true));
            case "MORE_INFORMATION_REQUIRED" -> List.of(new AvailableAction("RESUBMIT", "Resubmit for review", false));
            default -> List.of();
        };
    }
    @Override @Transactional
    public ActionResult executeAction(ExecuteActionCommand command) {
        var prior = events.findByIdempotencyKey(command.idempotencyKey());
        if (prior.isPresent()) {
            var event = prior.get();
            if (!event.getApplicationId().equals(command.applicationId()) || !event.getAction().equals(command.action())
                    || !event.getActor().equals(command.actor()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key was already used for another action");
            return new ActionResult(event.getApplicationId(), event.getToStatus(), event.getAction());
        }
        MockWorkflowCase c = find(command.applicationId());
        String before = c.getStatus();
        String next = switch (command.action()) {
            case "SUBMIT_FOR_REVIEW" -> requireState(c, List.of("DRAFT", "DATA_COLLECTION"), "READY_FOR_REVIEW");
            case "START_REVIEW" -> requireReviewer(command, c, List.of("READY_FOR_REVIEW"), "UNDER_REVIEW");
            case "APPROVE" -> requireReviewer(command, c, List.of("UNDER_REVIEW"), "APPROVED");
            case "REJECT" -> requireReviewer(command, c, List.of("UNDER_REVIEW"), "REJECTED");
            case "REQUEST_INFORMATION" -> requireReviewer(command, c, List.of("UNDER_REVIEW"), "MORE_INFORMATION_REQUIRED");
            case "RESUBMIT" -> requireState(c, List.of("MORE_INFORMATION_REQUIRED"), "READY_FOR_REVIEW");
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported workflow action");
        };
        c.setStatus(next);
        events.save(new WorkflowActionEvent(command.applicationId(), command.action(), command.actor(), before,
                next, command.idempotencyKey()));
        return new ActionResult(c.getId(), next, command.action());
    }
    private String requireReviewer(ExecuteActionCommand command, MockWorkflowCase c, List<String> allowed, String next) {
        if (!"REVIEWER".equals(command.actorRole()) && !"ADMIN".equals(command.actorRole()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Reviewer permission is required");
        return requireState(c, allowed, next);
    }
    private String requireState(MockWorkflowCase c, List<String> allowed, String next) {
        if (!allowed.contains(c.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Action is no longer available for status " + c.getStatus());
        return next;
    }
    private MockWorkflowCase find(String id) {
        return cases.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
    }
}
