package com.awp.agent;

import com.awp.common.Json;
import com.awp.execution.AgentActivityService;
import com.awp.execution.AgentRunContext;
import com.awp.registry.ProcessDefinitionRepository;
import com.awp.registry.ToolDefinitionRepository;
import com.awp.tools.ToolExecutionService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.*;

@Component
public class AgentToolCallbackFactory {
    private static final int MAX_TOOL_CALLS_PER_RUN = 5;

    private final ProcessDefinitionRepository processes;
    private final ToolDefinitionRepository tools;
    private final ToolExecutionService execution;
    private final AgentActivityService activity;
    private final Json json;

    public AgentToolCallbackFactory(ProcessDefinitionRepository processes, ToolDefinitionRepository tools,
                                    ToolExecutionService execution, AgentActivityService activity, Json json) {
        this.processes = processes;
        this.tools = tools;
        this.execution = execution;
        this.activity = activity;
        this.json = json;
    }

    public List<ToolCallback> forProcess(String processId, AgentRunContext run, Authentication actor) {
        Map<String, Object> definition = processes.findById(processId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Process not found")).getDefinition();
        List<String> enabled = stringList(definition.get("enabledTools"));
        List<ToolCallback> callbacks = enabled.stream()
                .map(id -> tools.findById(id).orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.CONFLICT,
                                "Process references an unknown tool: " + id)))
                .filter(tool -> !Boolean.TRUE.equals(tool.getConfiguration().get("confirmationRequired")))
                .map(tool -> callback(tool, run, actor))
                .toList();
        activity.record(run, "TOOLS_AVAILABLE", "SUCCEEDED",
                callbacks.size() + " tools available to the agent",
                Map.of("toolIds", callbacks.stream()
                        .map(callback -> callback.getToolDefinition().name()).toList()), null, 0);
        return callbacks;
    }

    private ToolCallback callback(com.awp.registry.ToolDefinition registeredTool,
                                  AgentRunContext run, Authentication actor) {
        String toolId = registeredTool.getToolId();
        Map<String, Object> inputSchema = stringMap(registeredTool.getConfiguration().get("inputSchema"));
        ToolDefinition definition = ToolDefinition.builder()
                .name(toolId)
                .description(registeredTool.getDescription())
                .inputSchema(json.write(toJsonSchema(inputSchema)))
                .build();
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return definition;
            }

            @Override
            public String call(String toolInput) {
                int iteration = run.nextToolCall();
                if (iteration > MAX_TOOL_CALLS_PER_RUN) {
                    activity.record(run, "TOOL_LIMIT_REACHED", "FAILED",
                            "Agent stopped after reaching the tool-call limit",
                            Map.of("limit", MAX_TOOL_CALLS_PER_RUN), toolId, iteration);
                    throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                            "Agent tool-call limit reached");
                }
                Map<String, Object> input = json.map(toolInput);
                Map<String, Object> result = execution.execute(toolId, input, actor, run, iteration);
                return json.write(result.get("result"));
            }
        };
    }

    private Map<String, Object> toJsonSchema(Map<String, Object> fields) {
        Map<String, Object> properties = new LinkedHashMap<>();
        fields.forEach((name, type) -> properties.put(name, Map.of("type", type)));
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", new ArrayList<>(fields.keySet()));
        schema.put("additionalProperties", false);
        return schema;
    }

    private List<String> stringList(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        return list.stream().filter(String.class::isInstance).map(String.class::cast).toList();
    }

    private Map<String, Object> stringMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) return Map.of();
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, item) -> {
            if (key instanceof String text && item instanceof String) result.put(text, item);
        });
        return result;
    }
}
