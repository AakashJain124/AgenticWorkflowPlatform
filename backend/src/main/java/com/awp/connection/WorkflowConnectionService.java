package com.awp.connection;

import com.awp.connection.WorkflowConnectionController.ConnectionRequest;
import com.awp.tools.RestToolPolicy;
import com.awp.workflow.WorkflowProviderRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

@Service
public class WorkflowConnectionService {
    private static final Set<String> ENVIRONMENTS = Set.of("DEVELOPMENT", "TEST", "STAGING", "PRODUCTION");
    private static final Map<String, Set<String>> REQUIRED_SETTINGS = Map.of(
            "NONE", Set.of(),
            "BASIC", Set.of("username", "secretVariable"),
            "OAUTH2_CLIENT_CREDENTIALS", Set.of("tokenUrl", "clientId", "secretVariable"));
    private static final Set<String> OPTIONAL_OAUTH_SETTINGS = Set.of("scope", "audience");

    private final WorkflowConnectionRepository connections;
    private final WorkflowConnectionTester tester;
    private final RestToolPolicy hostPolicy;
    private final WorkflowProviderRegistry providers;

    public WorkflowConnectionService(WorkflowConnectionRepository connections, WorkflowConnectionTester tester,
                                     RestToolPolicy hostPolicy, WorkflowProviderRegistry providers) {
        this.connections = connections;
        this.tester = tester;
        this.hostPolicy = hostPolicy;
        this.providers = providers;
    }

    public List<Map<String, Object>> list() {
        return connections.findAll().stream()
                .sorted(Comparator.comparing(WorkflowConnection::getName, String.CASE_INSENSITIVE_ORDER))
                .map(this::view).toList();
    }

    public Map<String, Object> create(ConnectionRequest request) {
        validate(request);
        if (connections.existsById(request.connectionId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Connection ID " + request.connectionId() + " is already in use");
        return save(new WorkflowConnection(request.connectionId(), request.providerType()), request);
    }

    public Map<String, Object> update(ConnectionRequest request) {
        validate(request);
        WorkflowConnection connection = find(request.connectionId());
        // Processes rely on the connection having the same provider as they do.
        if (!connection.getProviderType().equals(request.providerType()))
            throw badRequest("The provider of a saved connection cannot be changed");
        return save(connection, request);
    }

    /** Not transactional on purpose: no database connection is held while waiting for the remote server. */
    public Map<String, Object> test(String connectionId) {
        WorkflowConnection connection = find(connectionId);
        connection.recordTest(tester.test(connection), Instant.now());
        return view(connections.save(connection));
    }

    private Map<String, Object> save(WorkflowConnection connection, ConnectionRequest request) {
        connection.update(request.name().trim(), request.environment(), request.baseUrl(), request.testPath(),
                request.authType(), new LinkedHashMap<>(request.authSettings()));
        return view(connections.save(connection));
    }

    private WorkflowConnection find(String connectionId) {
        return connections.findById(connectionId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Connection not found"));
    }

    private void validate(ConnectionRequest request) {
        if (providers.list().stream().noneMatch(
                provider -> provider.needsConnection() && provider.id().equals(request.providerType())))
            throw badRequest("No workflow system that uses connections has the ID " + request.providerType());
        if (!ENVIRONMENTS.contains(request.environment()))
            throw badRequest("Environment must be DEVELOPMENT, TEST, STAGING or PRODUCTION");
        requireUrl(request.baseUrl(), "Server URL");
        if (!request.testPath().matches("/[A-Za-z0-9._~/-]*"))
            throw badRequest("Test path must start with / and contain only a plain path");
        validateSettings(request.authType(), request.authSettings());
    }

    private void validateSettings(String authType, Map<String, Object> settings) {
        Set<String> required = REQUIRED_SETTINGS.get(authType);
        if (required == null)
            throw badRequest("Sign-in method must be NONE, BASIC or OAUTH2_CLIENT_CREDENTIALS");
        for (Map.Entry<String, Object> setting : settings.entrySet()) {
            // Refusing unknown names also stops a password being stored under a name of its own.
            if (!required.contains(setting.getKey()) && !("OAUTH2_CLIENT_CREDENTIALS".equals(authType)
                    && OPTIONAL_OAUTH_SETTINGS.contains(setting.getKey())))
                throw badRequest("Sign-in settings contain an unsupported property: " + setting.getKey());
            if (!(setting.getValue() instanceof String text) || text.isBlank() || text.length() > 1000)
                throw badRequest("Sign-in setting " + setting.getKey() + " must be text");
        }
        for (String name : required)
            if (!settings.containsKey(name)) throw badRequest("Sign-in setting " + name + " is required");
        if (settings.get("secretVariable") instanceof String variable
                && !variable.matches(WorkflowConnectionTester.SECRET_VARIABLE_PATTERN))
            throw badRequest("Secret variable must start with " + WorkflowConnectionTester.SECRET_VARIABLE_PREFIX
                    + " and use only capital letters, digits and underscores");
        if (settings.get("tokenUrl") instanceof String tokenUrl) requireUrl(tokenUrl, "Token URL");
    }

    private void requireUrl(String url, String label) {
        try {
            hostPolicy.parseEndpoint(url);
        } catch (ResponseStatusException e) {
            throw badRequest(label + " must be a full http or https address without credentials, query or fragment");
        }
    }

    private Map<String, Object> view(WorkflowConnection connection) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("connectionId", connection.getConnectionId());
        result.put("name", connection.getName());
        result.put("providerType", connection.getProviderType());
        result.put("environment", connection.getEnvironment());
        result.put("baseUrl", connection.getBaseUrl());
        result.put("testPath", connection.getTestPath());
        result.put("authType", connection.getAuthType());
        result.put("authSettings", connection.getAuthSettings());
        result.put("lastTest", connection.getLastTest());
        result.put("lastTestedAt", connection.getLastTestedAt());
        return result;
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
