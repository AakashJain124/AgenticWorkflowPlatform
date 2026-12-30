package com.awp.workflow;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Component
@ProviderType(value = "CAMUNDA", name = "Camunda", description = "Camunda 8, through its REST API.",
        exampleUrl = "https://camunda-dev.example.com", testPath = "/v2/topology", ready = false)
public class CamundaWorkflowProvider implements WorkflowProvider {
    private ResponseStatusException unconfigured() {
        return new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED,
                "Camunda adapter is an extension point only; configure and integration-test it before use");
    }
    public ApplicationReference createApplication(CreateApplicationCommand command) { throw unconfigured(); }
    public ApplicationDetails getApplication(String applicationId) { throw unconfigured(); }
    public UpdateResult updateApplication(UpdateApplicationCommand command) { throw unconfigured(); }
    public List<AvailableAction> getAvailableActions(String applicationId) { throw unconfigured(); }
    public ActionResult executeAction(ExecuteActionCommand command) { throw unconfigured(); }
}
