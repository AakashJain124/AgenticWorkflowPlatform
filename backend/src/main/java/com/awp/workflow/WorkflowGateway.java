package com.awp.workflow;

import com.awp.application.PlatformApplication;
import com.awp.registry.ProcessDefinitionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

@Service
public class WorkflowGateway {
    private final WorkflowProviderRegistry providers;
    private final ProcessDefinitionRepository processDefinitions;
    public WorkflowGateway(WorkflowProviderRegistry providers, ProcessDefinitionRepository processDefinitions) {
        this.providers = providers; this.processDefinitions = processDefinitions;
    }
    private WorkflowProvider providerFor(String processId) {
        var process = processDefinitions.findById(processId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Process not found"));
        return providers.resolve(process.getWorkflowProvider());
    }
    @Transactional
    public WorkflowProvider.ApplicationReference create(PlatformApplication app) {
        return providerFor(app.getProcessId()).createApplication(new WorkflowProvider.CreateApplicationCommand(
                app.getProcessId(), app.getId(), app.getFields()));
    }
    public WorkflowProvider.ApplicationDetails get(String processId, String id) { return providerFor(processId).getApplication(id); }
    @Transactional
    public WorkflowProvider.UpdateResult update(PlatformApplication app, Map<String, Object> fields) {
        return providerFor(app.getProcessId()).updateApplication(new WorkflowProvider.UpdateApplicationCommand(app.getId(), fields));
    }
    public List<WorkflowProvider.AvailableAction> actions(String processId, String id) {
        return providerFor(processId).getAvailableActions(id);
    }
    @Transactional
    public WorkflowProvider.ActionResult action(String processId, WorkflowProvider.ExecuteActionCommand command) {
        return providerFor(processId).executeAction(command);
    }
}
