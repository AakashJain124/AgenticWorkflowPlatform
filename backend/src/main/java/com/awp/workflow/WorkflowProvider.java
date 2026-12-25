package com.awp.workflow;

import java.util.List;
import java.util.Map;

public interface WorkflowProvider {
    ApplicationReference createApplication(CreateApplicationCommand command);
    ApplicationDetails getApplication(String applicationId);
    UpdateResult updateApplication(UpdateApplicationCommand command);
    List<AvailableAction> getAvailableActions(String applicationId);
    ActionResult executeAction(ExecuteActionCommand command);

    record CreateApplicationCommand(String processId, String applicationId, Map<String, Object> fields) {}
    record UpdateApplicationCommand(String applicationId, Map<String, Object> fields) {}
    record ExecuteActionCommand(String applicationId, String action, String actor, String actorRole,
                                String idempotencyKey) {}
    record ApplicationReference(String applicationId, String status) {}
    record ApplicationDetails(String applicationId, String processId, String status, Map<String, Object> fields) {}
    record UpdateResult(String applicationId, String status) {}
    record AvailableAction(String action, String label, boolean requiresReviewer) {}
    record ActionResult(String applicationId, String status, String action) {}
}
