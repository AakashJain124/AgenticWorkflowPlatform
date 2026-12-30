package com.awp.registry;

import com.awp.connection.WorkflowConnectionRepository;
import com.awp.tools.RestToolPolicy;
import com.awp.workflow.WorkflowProviderRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
public class AdminRegistryService {
    private static final Set<String> TOOL_CONFIG_KEYS = Set.of(
            "permission", "inputSchema", "outputSchema", "confirmationRequired", "timeoutMillis",
            "endpoint", "method");
    private static final Set<String> FIELD_TYPES = Set.of("string", "number", "boolean");
    private static final Set<String> OUTPUT_TYPES = Set.of("string", "number", "boolean", "array", "object");
    private static final Set<String> MOCK_TOOL_IDS = Set.of("CUSTOMER_SEARCH", "COMPANY_REGISTRY_LOOKUP");

    private final ProcessDefinitionRepository processes;
    private final ToolDefinitionRepository tools;
    private final WorkflowProviderRegistry providers;
    private final RestToolPolicy restToolPolicy;
    private final WorkflowConnectionRepository connections;

    public AdminRegistryService(ProcessDefinitionRepository processes, ToolDefinitionRepository tools,
                                WorkflowProviderRegistry providers, RestToolPolicy restToolPolicy,
                                WorkflowConnectionRepository connections) {
        this.processes = processes;
        this.tools = tools;
        this.providers = providers;
        this.restToolPolicy = restToolPolicy;
        this.connections = connections;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listProcesses() {
        return processes.findAll().stream().map(this::processView).toList();
    }

    @Transactional
    public Map<String, Object> saveProcess(ProcessRequest request) {
        validateProcess(request);
        Map<String, Object> definition = new LinkedHashMap<>(request.definition());
        definition.put("processId", request.processId());
        definition.put("name", request.name());
        definition.put("description", request.description());
        definition.put("workflowProvider", request.workflowProvider());
        ProcessDefinition process = processes.findById(request.processId())
                .orElseGet(() -> new ProcessDefinition(request.processId(), request.name(),
                        request.description(), request.workflowProvider(), definition));
        process.update(request.name(), request.description(), request.workflowProvider(), definition);
        return processView(processes.save(process));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTools() {
        return tools.findAll().stream().map(this::toolView).toList();
    }

    @Transactional
    public Map<String, Object> saveTool(ToolRequest request) {
        validateTool(request);
        ToolDefinition tool = new ToolDefinition(request.toolId(), request.name(), request.description(),
                request.providerType(), new LinkedHashMap<>(request.configuration()));
        return toolView(tools.save(tool));
    }

    public List<WorkflowProviderRegistry.ProviderInfo> listProviders() {
        return providers.list();
    }

    public Set<String> allowedRestHosts() {
        return restToolPolicy.allowedHosts();
    }

    private void validateProcess(ProcessRequest request) {
        if (!request.processId().matches("[A-Z][A-Z0-9_]{1,119}"))
            throw badRequest("Process ID must use uppercase letters, digits, and underscores");
        if (request.name().length() > 255 || request.description().length() > 1000)
            throw badRequest("Process name or description is too long");
        providers.resolve(request.workflowProvider());
        Map<String, Object> definition = request.definition();
        validateFieldList(definition.get("requiredFields"), "requiredFields");
        validateFieldList(definition.getOrDefault("optionalFields", List.of()), "optionalFields");
        requireStringList(definition.get("requiredDocuments"), "requiredDocuments");
        requireStringList(definition.get("capabilities"), "capabilities");
        for (String toolId : requireStringList(definition.getOrDefault("enabledTools", List.of()), "enabledTools")) {
            if (!tools.existsById(toolId)) throw badRequest("Unknown enabled tool: " + toolId);
        }
        Object humanReview = definition.get("humanReviewRequired");
        if (humanReview != null && !(humanReview instanceof Boolean))
            throw badRequest("humanReviewRequired must be a boolean");
        validateConnection(definition.get("connectionId"), request.workflowProvider());
    }

    private void validateConnection(Object connectionId, String workflowProvider) {
        if (connectionId == null) return;
        if (!(connectionId instanceof String id) || connections.findById(id)
                .filter(connection -> connection.getProviderType().equals(workflowProvider)).isEmpty())
            throw badRequest("connectionId must name a saved " + workflowProvider + " connection");
    }

    private void validateFieldList(Object value, String fieldName) {
        if (!(value instanceof List<?> fields) || fields.size() > 100)
            throw badRequest(fieldName + " must be a list of at most 100 fields");
        Set<String> names = new HashSet<>();
        for (Object item : fields) {
            if (!(item instanceof Map<?, ?> field)
                    || !(field.get("name") instanceof String name)
                    || !name.matches("[A-Za-z][A-Za-z0-9_]{0,79}")
                    || !(field.get("type") instanceof String type)
                    || !FIELD_TYPES.contains(type)
                    || !names.add(name)) {
                throw badRequest(fieldName + " contains an invalid or duplicate field");
            }
        }
    }

    private List<String> requireStringList(Object value, String fieldName) {
        if (!(value instanceof List<?> items) || items.size() > 100)
            throw badRequest(fieldName + " must be a list of at most 100 values");
        List<String> result = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (Object item : items) {
            if (!(item instanceof String text) || text.isBlank() || text.length() > 120)
                throw badRequest(fieldName + " contains an invalid value");
            if (!unique.add(text)) throw badRequest(fieldName + " must not contain duplicates");
            result.add(text);
        }
        return result;
    }

    private void validateTool(ToolRequest request) {
        if (!request.toolId().matches("[A-Z][A-Z0-9_]{1,119}"))
            throw badRequest("Tool ID must use uppercase letters, digits, and underscores");
        if (request.name().length() > 255 || request.description().length() > 1000)
            throw badRequest("Tool name or description is too long");
        if (!Set.of("MOCK_API", "REST_API").contains(request.providerType()))
            throw badRequest("Supported tool providers are MOCK_API and REST_API");
        Map<String, Object> configuration = request.configuration();
        if (!TOOL_CONFIG_KEYS.containsAll(configuration.keySet()))
            throw badRequest("Tool configuration contains unsupported properties");
        if (!(configuration.get("permission") instanceof String permission)
                || !permission.matches("[A-Z][A-Z0-9_]{1,79}"))
            throw badRequest("Tool permission is required");
        validateSchema(configuration.get("inputSchema"), FIELD_TYPES, "inputSchema");
        validateSchema(configuration.get("outputSchema"), OUTPUT_TYPES, "outputSchema");
        Object confirmation = configuration.get("confirmationRequired");
        if (confirmation != null && !(confirmation instanceof Boolean))
            throw badRequest("confirmationRequired must be a boolean");
        Object timeout = configuration.get("timeoutMillis");
        if (timeout != null && (!(timeout instanceof Number number)
                || number.intValue() < 100 || number.intValue() > 30000))
            throw badRequest("timeoutMillis must be between 100 and 30000");
        if ("MOCK_API".equals(request.providerType()) && !MOCK_TOOL_IDS.contains(request.toolId()))
            throw badRequest("No mock implementation is registered for this tool ID");
        if ("REST_API".equals(request.providerType())) {
            if (!(configuration.get("endpoint") instanceof String endpoint))
                throw badRequest("REST tools require an endpoint");
            restToolPolicy.parseEndpoint(endpoint);
            if (!Set.of("GET", "POST").contains(configuration.get("method")))
                throw badRequest("REST tool method must be GET or POST");
        }
    }

    private void validateSchema(Object value, Set<String> allowedTypes, String name) {
        if (!(value instanceof Map<?, ?> schema) || schema.isEmpty() || schema.size() > 50)
            throw badRequest(name + " must contain between 1 and 50 fields");
        for (Map.Entry<?, ?> field : schema.entrySet()) {
            if (!(field.getKey() instanceof String key)
                    || !key.matches("[A-Za-z][A-Za-z0-9_]{0,79}")
                    || !(field.getValue() instanceof String type)
                    || !allowedTypes.contains(type)) {
                throw badRequest(name + " contains an unsupported field or type");
            }
        }
    }

    private Map<String, Object> processView(ProcessDefinition process) {
        Map<String, Object> result = new LinkedHashMap<>(process.getDefinition());
        result.put("processId", process.getProcessId());
        result.put("name", process.getName());
        result.put("description", process.getDescription());
        result.put("workflowProvider", process.getWorkflowProvider());
        return result;
    }

    private Map<String, Object> toolView(ToolDefinition tool) {
        Map<String, Object> result = new LinkedHashMap<>(tool.getConfiguration());
        result.put("toolId", tool.getToolId());
        result.put("name", tool.getName());
        result.put("description", tool.getDescription());
        result.put("providerType", tool.getProviderType());
        return result;
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    public record ProcessRequest(String processId, String name, String description, String workflowProvider,
                                 Map<String, Object> definition) {}
    public record ToolRequest(String toolId, String name, String description, String providerType,
                              Map<String, Object> configuration) {}
}
