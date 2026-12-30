package com.awp.registry;

import com.awp.workflow.WorkflowProviderRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminRegistryController {
    private final AdminRegistryService registry;

    public AdminRegistryController(AdminRegistryService registry) {
        this.registry = registry;
    }

    @GetMapping("/processes")
    public List<Map<String, Object>> processes() {
        return registry.listProcesses();
    }

    @PostMapping("/processes")
    public Map<String, Object> createProcess(@Valid @RequestBody ProcessRequest request) {
        return registry.saveProcess(request.toServiceRequest());
    }

    @PutMapping("/processes/{processId}")
    public Map<String, Object> updateProcess(@PathVariable String processId,
                                             @Valid @RequestBody ProcessRequest request) {
        if (!processId.equals(request.processId()))
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Process ID cannot be changed");
        return registry.saveProcess(request.toServiceRequest());
    }

    @GetMapping("/tools")
    public List<Map<String, Object>> tools() {
        return registry.listTools();
    }

    @PostMapping("/tools")
    public Map<String, Object> createTool(@Valid @RequestBody ToolRequest request) {
        return registry.saveTool(request.toServiceRequest());
    }

    @PutMapping("/tools/{toolId}")
    public Map<String, Object> updateTool(@PathVariable String toolId,
                                          @Valid @RequestBody ToolRequest request) {
        if (!toolId.equals(request.toolId()))
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Tool ID cannot be changed");
        return registry.saveTool(request.toServiceRequest());
    }

    /** Workflow systems that have a connector in the code. Adding one is a code change, not a setting. */
    @GetMapping("/providers")
    public List<WorkflowProviderRegistry.ProviderInfo> providers() {
        return registry.listProviders();
    }

    @GetMapping("/tool-hosts")
    public Set<String> toolHosts() {
        return registry.allowedRestHosts();
    }

    public record ProcessRequest(
            @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{1,119}") String processId,
            @NotBlank String name,
            @NotBlank String description,
            @NotBlank String workflowProvider,
            @NotNull Map<String, Object> definition) {
        AdminRegistryService.ProcessRequest toServiceRequest() {
            return new AdminRegistryService.ProcessRequest(processId, name, description, workflowProvider, definition);
        }
    }

    public record ToolRequest(
            @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{1,119}") String toolId,
            @NotBlank String name,
            @NotBlank String description,
            @NotBlank String providerType,
            @NotNull Map<String, Object> configuration) {
        AdminRegistryService.ToolRequest toServiceRequest() {
            return new AdminRegistryService.ToolRequest(toolId, name, description, providerType, configuration);
        }
    }
}
