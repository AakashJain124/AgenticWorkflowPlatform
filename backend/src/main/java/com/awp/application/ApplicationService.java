package com.awp.application;

import com.awp.registry.ProcessDefinitionRepository;
import com.awp.registry.ProcessDefinition;
import com.awp.documents.DocumentRepository;
import com.awp.conversation.ConversationRepository;
import com.awp.workflow.WorkflowGateway;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
public class ApplicationService {
    private final ApplicationRepository applications;
    private final ProcessDefinitionRepository processes;
    private final WorkflowGateway workflow;
    private final DocumentRepository documents;
    private final ConversationRepository conversations;
    public ApplicationService(ApplicationRepository applications, ProcessDefinitionRepository processes,
                              WorkflowGateway workflow, DocumentRepository documents,
                              ConversationRepository conversations) {
        this.applications = applications; this.processes = processes; this.workflow = workflow;
        this.documents = documents; this.conversations = conversations;
    }
    @Transactional
    public PlatformApplication create(String processId, Map<String, Object> fields, String actor, String idempotencyKey) {
        return create(processId, fields, actor, idempotencyKey, null);
    }
    @Transactional
    public PlatformApplication create(String processId, Map<String, Object> fields, String actor,
                                      String idempotencyKey, String conversationId) {
        if (idempotencyKey != null) {
            var existing = applications.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                if (!existing.get().getCreatedBy().equals(actor))
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Idempotency key belongs to another employee");
                if (!existing.get().getProcessId().equals(processId)
                        || !Objects.equals(existing.get().getConversationId(), conversationId))
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency key was already used for a different application request");
                return existing.get();
            }
        }
        var process = processes.findById(processId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Process not found"));
        if (conversationId != null) {
            var conversation = conversations.findById(conversationId).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found"));
            if (!conversation.getOwner().equals(actor))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Conversation access denied");
        }
        Map<String, Object> normalizedFields = normalizeFields(process.getDefinition(),
                fields == null ? Map.of() : fields);
        Map<String, Object> provenance = new LinkedHashMap<>();
        normalizedFields.keySet().forEach(name -> provenance.put(name, Map.of(
                "source", conversationId == null ? "EMPLOYEE_INPUT" : "CONVERSATION",
                "conversationId", conversationId == null ? "" : conversationId,
                "verificationStatus", "UNVERIFIED")));
        PlatformApplication app = new PlatformApplication(processId, process.getWorkflowProvider(),
                normalizedFields, provenance, actor, idempotencyKey, conversationId);
        return applications.save(app);
    }
    @Transactional(readOnly = true)
    public PlatformApplication get(String id) { return find(id); }
    @Transactional(readOnly = true)
    public List<PlatformApplication> list() { return applications.findAll(); }
    @Transactional
    public PlatformApplication update(String id, Map<String, Object> patch) {
        PlatformApplication app = find(id);
        Map<String, Object> fields = new LinkedHashMap<>(app.getFields());
        fields.putAll(patch);
        fields = normalizeFields(processes.findById(app.getProcessId()).map(ProcessDefinition::getDefinition)
                .orElse(Map.of()), fields);
        Map<String, Object> provenance = new LinkedHashMap<>(app.getFieldProvenance());
        patch.keySet().forEach(name -> provenance.put(name, Map.of("source", "EMPLOYEE_EDIT",
                "conversationId", app.getConversationId() == null ? "" : app.getConversationId(),
                "verificationStatus", "UNVERIFIED")));
        app.update(fields, provenance);
        if (app.getExternalReference() != null) workflow.update(app, fields);
        return app;
    }
    public Map<String, Object> fields(PlatformApplication app) { return app.getFields(); }
    public Map<String, Object> fieldProvenance(PlatformApplication app) { return app.getFieldProvenance(); }
    public List<String> missingRequiredFields(PlatformApplication app) {
        Map<String, Object> definition = processes.findById(app.getProcessId()).map(ProcessDefinition::getDefinition)
                .orElse(Map.of());
        Object requiredFields = definition.get("requiredFields");
        if (!(requiredFields instanceof List<?> required)) return List.of();
        Map<String, Object> current = fields(app);
        return required.stream().filter(item -> item instanceof Map<?, ?>)
                .map(item -> ((Map<?, ?>) item).get("name")).filter(Objects::nonNull).map(Object::toString)
                .filter(name -> current.get(name) == null || current.get(name).toString().isBlank()).toList();
    }
    private Map<String, Object> normalizeFields(Map<String, Object> definition, Map<String, Object> fields) {
        Map<String, String> types = new HashMap<>();
        for (String group : List.of("requiredFields", "optionalFields")) {
            Object raw = definition.get(group);
            if (raw instanceof List<?> list) for (Object item : list) {
                if (item instanceof Map<?, ?> field && field.get("name") != null)
                    types.put(field.get("name").toString(),
                            field.get("type") == null ? "string" : field.get("type").toString());
            }
        }
        Map<String, Object> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : fields.entrySet()) {
            String type = types.get(entry.getKey());
            if (type == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Field is not configured for this process: " + entry.getKey());
            Object value = entry.getValue();
            if (value == null || (value instanceof String s && s.isBlank())) {
                normalized.put(entry.getKey(), value);
            } else if ("number".equals(type)) {
                try { normalized.put(entry.getKey(), new java.math.BigDecimal(value.toString())); }
                catch (NumberFormatException e) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Field '" + entry.getKey() + "' must be a number");
                }
            } else if ("string".equals(type) && value instanceof String) {
                normalized.put(entry.getKey(), value);
            } else if ("boolean".equals(type) && value instanceof Boolean) {
                normalized.put(entry.getKey(), value);
            } else {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Field '" + entry.getKey() + "' must be " + type);
            }
        }
        return normalized;
    }
    public List<String> missingRequiredDocuments(PlatformApplication app) {
        Map<String, Object> definition = processes.findById(app.getProcessId()).map(ProcessDefinition::getDefinition)
                .orElse(Map.of());
        Object requiredDocuments = definition.get("requiredDocuments");
        if (!(requiredDocuments instanceof List<?> required)) return List.of();
        Set<String> present = new HashSet<>();
        documents.findByApplicationId(app.getId()).forEach(d -> present.add(d.getDocumentType()));
        return required.stream().map(Object::toString).filter(type -> !present.contains(type)).toList();
    }
    PlatformApplication find(String id) {
        return applications.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
    }
    @Transactional
    public PlatformApplication submit(String id) {
        return submit(id, "employee");
    }
    @Transactional
    public PlatformApplication submit(String id, String actor) {
        PlatformApplication app = find(id);
        List<String> missing = missingRequiredFields(app);
        List<String> missingDocs = missingRequiredDocuments(app);
        if (!missing.isEmpty() || !missingDocs.isEmpty()) {
            List<String> reasons = new ArrayList<>();
            if (!missing.isEmpty()) reasons.add("fields: " + String.join(", ", missing));
            if (!missingDocs.isEmpty()) reasons.add("documents: " + String.join(", ", missingDocs));
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Required information is missing (" + String.join("; ", reasons) + ")");
        }
        boolean firstSubmission = app.getExternalReference() == null;
        if (firstSubmission) {
            var reference = workflow.create(app);
            app.setWorkflowResult(reference.applicationId(), reference.status());
        }
        String submitAction = "MORE_INFORMATION_REQUIRED".equals(app.getStatus()) ? "RESUBMIT" : "SUBMIT_FOR_REVIEW";
        var result = workflow.action(app.getProcessId(),
                new com.awp.workflow.WorkflowProvider.ExecuteActionCommand(app.getId(), submitAction,
                        actor, "EMPLOYEE", "submit-" + app.getId()));
        app.setWorkflowResult(app.getId(), result.status());
        return app;
    }
    public List<com.awp.workflow.WorkflowProvider.AvailableAction> actions(PlatformApplication app) {
        if (app.getExternalReference() == null) return List.of();
        return workflow.actions(app.getProcessId(), app.getId());
    }
    @Transactional
    public Map<String, Object> reviewerAction(String id, String action, String actor, String actorRole) {
        PlatformApplication app = find(id);
        if (app.getExternalReference() == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Application has not been submitted");
        var result = workflow.action(app.getProcessId(),
                new com.awp.workflow.WorkflowProvider.ExecuteActionCommand(id, action, actor, actorRole,
                        "review-" + id + "-" + action));
        app.setWorkflowResult(id, result.status());
        return Map.of("applicationId", id, "status", result.status(), "action", action, "actor", actor);
    }
}
