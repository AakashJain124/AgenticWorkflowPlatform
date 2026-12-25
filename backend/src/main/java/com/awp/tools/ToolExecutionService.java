package com.awp.tools;

import com.awp.common.Json;
import com.awp.execution.ToolExecution;
import com.awp.execution.ToolExecutionRepository;
import com.awp.execution.AgentActivityService;
import com.awp.execution.AgentRunContext;
import com.awp.conversation.ConversationRepository;
import com.awp.registry.ToolDefinitionRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.stream.Collectors;

@Service
public class ToolExecutionService {
    private static final int MAX_RESPONSE_BYTES = 1_048_576;
    private final ToolDefinitionRepository definitions;
    private final ToolAuthorizationService authorization;
    private final ToolExecutionRepository executions;
    private final MockEnterpriseService enterprise;
    private final Json json;
    private final AgentActivityService activity;
    private final ConversationRepository conversations;
    private final RestToolPolicy restToolPolicy;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public ToolExecutionService(ToolDefinitionRepository definitions, ToolAuthorizationService authorization,
                                ToolExecutionRepository executions, MockEnterpriseService enterprise, Json json,
                                AgentActivityService activity, ConversationRepository conversations,
                                RestToolPolicy restToolPolicy) {
        this.definitions = definitions; this.authorization = authorization;
        this.executions = executions; this.enterprise = enterprise; this.json = json;
        this.activity = activity; this.conversations = conversations; this.restToolPolicy = restToolPolicy;
    }

    public Map<String, Object> execute(String toolId, Map<String, Object> input, Authentication actor) {
        return execute(toolId, input, actor, (AgentRunContext) null, 0);
    }

    public Map<String, Object> execute(String toolId, Map<String, Object> input,
                                       Authentication actor, String conversationId) {
        AgentRunContext run = null;
        int iteration = 0;
        if (conversationId != null) {
            var conversation = conversations.findById(conversationId).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found"));
            if (!conversation.getOwner().equals(actor.getName()) && !hasRole(actor, "ROLE_ADMIN"))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Conversation access denied");
            run = activity.startRun(conversationId, actor.getName(), "USER_TOOL");
            iteration = run.nextToolCall();
            try {
                Map<String, Object> result = execute(toolId, input, actor, run, iteration);
                activity.record(run, "RUN_COMPLETED", "SUCCEEDED", "Tool request completed",
                        Map.of(), null, 0);
                return result;
            } catch (RuntimeException e) {
                activity.record(run, "RUN_FAILED", "FAILED", "Tool request failed",
                        Map.of("error", safeError(e)), null, 0);
                throw e;
            }
        }
        return execute(toolId, input, actor, run, iteration);
    }

    public Map<String, Object> execute(String toolId, Map<String, Object> input, Authentication actor,
                                       AgentRunContext run, int iteration) {
        var tool = definitions.findById(toolId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tool not found"));
        Map<String, Object> config = tool.getConfiguration();
        if (run != null) activity.record(run, "TOOL_CALL", "RUNNING",
                "Calling " + tool.getName(), Map.of("input", input), toolId, iteration);
        try {
            String permission = String.valueOf(config.getOrDefault("permission", "ADMIN_ONLY"));
            authorization.authorize(actor, permission);
            if (Boolean.TRUE.equals(config.get("confirmationRequired")))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This tool requires human confirmation and cannot be called automatically");
            validateInput(config, input);
            Map<String, Object> result = switch (tool.getProviderType()) {
                case "MOCK_API" -> executeMock(toolId, input);
                case "REST_API" -> executeRest(config, input);
                case "INTERNAL_SERVICE" -> throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED,
                        "Internal service tool is not configured");
                default -> throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED, "Unsupported tool provider");
            };
            validateOutput(config, result);
            executions.save(new ToolExecution(toolId, actor.getName(), "SUCCEEDED", json.write(result)));
            if (run != null) activity.record(run, "TOOL_RESULT", "SUCCEEDED",
                    tool.getName() + " returned a result", Map.of("output", result), toolId, iteration);
            return Map.of("executionStatus", "SUCCEEDED", "result", result);
        } catch (RuntimeException e) {
            executions.save(new ToolExecution(toolId, actor.getName(), "FAILED",
                    e.getMessage() == null ? "Tool execution failed" : e.getMessage()));
            if (run != null) activity.record(run, "TOOL_RESULT", "FAILED",
                    tool.getName() + " failed", Map.of("error", safeError(e)), toolId, iteration);
            throw e;
        }
    }

    private void validateInput(Map<String, Object> config, Map<String, Object> input) {
        Object rawSchema = config.get("inputSchema");
        if (!(rawSchema instanceof Map<?, ?> schema))
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Tool input schema is invalid");
        for (Object key : input.keySet()) {
            if (!schema.containsKey(key))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unexpected tool input field: " + key);
        }
        for (Map.Entry<?, ?> field : schema.entrySet()) {
            Object value = input.get(String.valueOf(field.getKey()));
            String type = String.valueOf(field.getValue());
            boolean valid = switch (type) {
                case "string" -> value instanceof String;
                case "number" -> value instanceof Number;
                case "boolean" -> value instanceof Boolean;
                default -> false;
            };
            if (!valid) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Tool input '" + field.getKey() + "' must be " + type);
        }
    }
    private void validateOutput(Map<String, Object> config, Map<String, Object> output) {
        Object rawSchema = config.get("outputSchema");
        if (!(rawSchema instanceof Map<?, ?> schema))
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Tool output schema is invalid");
        for (Map.Entry<String, Object> field : output.entrySet()) {
            String type = String.valueOf(schema.get(field.getKey()));
            Object value = field.getValue();
            boolean valid = switch (type) {
                case "string" -> value instanceof String;
                case "number" -> value instanceof Number;
                case "boolean" -> value instanceof Boolean;
                case "array" -> value instanceof java.util.List<?>;
                case "object" -> value instanceof Map<?, ?>;
                default -> false;
            };
            if (!valid) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Tool returned an invalid value for '" + field.getKey() + "'");
        }
    }
    private Map<String, Object> executeMock(String toolId, Map<String, Object> input) {
        return switch (toolId) {
            case "CUSTOMER_SEARCH" -> enterprise.searchCustomers(String.valueOf(input.getOrDefault("query", "")));
            case "COMPANY_REGISTRY_LOOKUP" -> enterprise.lookupCompany(String.valueOf(input.getOrDefault("registrationNumber", "")));
            default -> throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED, "Mock tool has no registered implementation");
        };
    }

    private Map<String, Object> executeRest(Map<String, Object> config, Map<String, Object> input) {
        String method = String.valueOf(config.get("method")).toUpperCase(Locale.ROOT);
        URI endpoint = restToolPolicy.requireAllowedEndpoint(String.valueOf(config.get("endpoint")));
        HttpRequest.Builder request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofMillis(timeoutMillis(config)))
                .header("Accept", "application/json");
        if ("GET".equals(method)) {
            String query = input.entrySet().stream()
                    .map(entry -> encode(entry.getKey()) + "=" + encode(String.valueOf(entry.getValue())))
                    .collect(Collectors.joining("&"));
            URI target = URI.create(endpoint + (query.isEmpty() ? "" : "?" + query));
            request.uri(target).GET();
        } else if ("POST".equals(method)) {
            request.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.write(input)));
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "REST tool method must be GET or POST");
        }
        try {
            HttpResponse<RestBody> response = httpClient.send(request.build(), ignored -> new LimitedBodySubscriber());
            if (response.body().tooLarge())
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "REST tool response exceeded 1 MB");
            if (response.statusCode() < 200 || response.statusCode() >= 300)
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "REST tool returned HTTP " + response.statusCode());
            try {
                return json.map(new String(response.body().bytes(), StandardCharsets.UTF_8));
            } catch (IllegalStateException e) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "REST tool did not return a JSON object", e);
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "REST tool request failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "REST tool request was interrupted", e);
        }
    }

    private int timeoutMillis(Map<String, Object> config) {
        Object value = config.get("timeoutMillis");
        return value instanceof Number number ? Math.max(100, Math.min(30000, number.intValue())) : 3000;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String safeError(RuntimeException error) {
        if (error instanceof ResponseStatusException response) return response.getReason();
        return "Tool execution failed";
    }

    private boolean hasRole(Authentication auth, String role) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(role));
    }

    private record RestBody(byte[] bytes, boolean tooLarge) {}

    private static final class LimitedBodySubscriber implements BodySubscriber<RestBody> {
        private final CompletableFuture<RestBody> body = new CompletableFuture<>();
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private Flow.Subscription subscription;

        @Override
        public CompletionStage<RestBody> getBody() {
            return body;
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(1);
        }

        @Override
        public void onNext(List<ByteBuffer> chunks) {
            if (body.isDone()) return;
            for (ByteBuffer chunk : chunks) {
                if ((long) bytes.size() + chunk.remaining() > MAX_RESPONSE_BYTES) {
                    subscription.cancel();
                    body.complete(new RestBody(new byte[0], true));
                    return;
                }
                byte[] next = new byte[chunk.remaining()];
                chunk.get(next);
                bytes.writeBytes(next);
            }
            subscription.request(1);
        }

        @Override
        public void onError(Throwable error) {
            body.completeExceptionally(error);
        }

        @Override
        public void onComplete() {
            body.complete(new RestBody(bytes.toByteArray(), false));
        }
    }
}
