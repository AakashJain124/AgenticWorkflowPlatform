package com.awp.connection;

import com.awp.common.Json;
import com.awp.connection.WorkflowConnectionController.ConnectionRequest;
import com.awp.tools.RestToolPolicy;
import com.awp.workflow.CamundaWorkflowProvider;
import com.awp.workflow.MockWorkflowProvider;
import com.awp.workflow.PegaWorkflowProvider;
import com.awp.workflow.WorkflowProviderRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WorkflowConnectionServiceTest {
    private static final String SECRET = "s3cret&value";
    private final Map<String, WorkflowConnection> stored = new HashMap<>();
    private final List<String> requests = Collections.synchronizedList(new ArrayList<>());
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("AWP_CONNECTION_PEGA_SECRET", SECRET).withProperty("DATABASE_PASSWORD", "db");
    private HttpServer server;
    private String url;
    private WorkflowConnectionService service;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            String path = exchange.getRequestURI().getPath();
            requests.add(exchange.getRequestMethod() + " " + path);
            int code = 404;
            String answer = "remote body";
            if (path.equals("/token")) {
                code = body.contains("client_secret=s3cret%26value") ? 200 : 401;
                answer = "{\"access_token\":\"abc\"}";
            } else if (path.equals("/empty-token")) {
                code = 200;
                answer = "null";
            } else if (path.equals("/prweb/cases")) {
                String basic = "Basic " + Base64.getEncoder().encodeToString(("awp:" + SECRET).getBytes(StandardCharsets.UTF_8));
                code = "Bearer abc".equals(authorization) || basic.equals(authorization) ? 200 : 401;
            } else if (path.equals("/prweb/moved")) {
                exchange.getResponseHeaders().add("Location", "/prweb/cases");
                code = 302;
            }
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(code, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort();
        service = service("127.0.0.1");
    }

    @AfterEach
    void stop() { server.stop(0); }

    private WorkflowConnectionService service(String allowedHosts) {
        var repository = mock(WorkflowConnectionRepository.class);
        when(repository.findById(any())).thenAnswer(call -> Optional.ofNullable(stored.get(call.<String>getArgument(0))));
        when(repository.existsById(any())).thenAnswer(call -> stored.containsKey(call.<String>getArgument(0)));
        when(repository.save(any())).thenAnswer(call -> {
            WorkflowConnection connection = call.getArgument(0);
            stored.put(connection.getConnectionId(), connection);
            return connection;
        });
        var policy = new RestToolPolicy(allowedHosts);
        return new WorkflowConnectionService(repository,
                new WorkflowConnectionTester(policy, environment, new Json(new ObjectMapper())), policy,
                new WorkflowProviderRegistry(List.of(new MockWorkflowProvider(null, null), new PegaWorkflowProvider(),
                        new CamundaWorkflowProvider())));
    }

    private ConnectionRequest request(String path, String authType, Map<String, Object> settings) {
        return new ConnectionRequest("PEGA_LENDING", "Pega Lending", "PEGA", "DEVELOPMENT", url + "/prweb/", path,
                authType, settings);
    }
    private Map<String, Object> oauth(String tokenPath, String secretVariable) {
        return Map.of("tokenUrl", url + tokenPath, "clientId", "awp", "secretVariable", secretVariable);
    }
    @SuppressWarnings("unchecked")
    private Map<String, Object> saveAndTest(ConnectionRequest request) {
        stored.clear();
        service.create(request);
        return (Map<String, Object>) service.test("PEGA_LENDING").get("lastTest");
    }
    private String error(int status, ConnectionRequest request) {
        var failure = assertThrows(ResponseStatusException.class, () -> service.create(request));
        assertEquals(status, failure.getStatusCode().value());
        return failure.getReason();
    }

    @Test
    void signsInWithOauthOrBasicAndNeverReportsTheSecretOrRemoteBody() {
        var result = saveAndTest(request("/cases", "OAUTH2_CLIENT_CREDENTIALS", oauth("/token", "AWP_CONNECTION_PEGA_SECRET")));
        assertEquals("CONNECTED", result.get("status"));
        assertEquals(List.of("POST /token", "GET /prweb/cases"), requests);
        assertFalse(result.toString().contains(SECRET) || result.toString().contains("remote body"));

        assertEquals("CONNECTED", saveAndTest(request("/cases", "BASIC",
                Map.of("username", "awp", "secretVariable", "AWP_CONNECTION_PEGA_SECRET"))).get("status"));
    }

    @Test
    void explainsWhichStepFailed() {
        var missing = saveAndTest(request("/cases", "OAUTH2_CLIENT_CREDENTIALS", oauth("/token", "AWP_CONNECTION_OTHER")));
        assertEquals("SIGN_IN_FAILED", missing.get("status"));
        assertTrue(missing.toString().contains("Set AWP_CONNECTION_OTHER"));
        assertTrue(requests.isEmpty());

        assertEquals("SIGN_IN_FAILED", saveAndTest(request("/cases", "NONE", Map.of())).get("status"));
        assertEquals("FAILED", saveAndTest(request("/missing", "NONE", Map.of())).get("status"));
        assertTrue(saveAndTest(request("/moved", "NONE", Map.of())).toString().contains("redirected"));
        assertEquals("FAILED", saveAndTest(request("/cases", "OAUTH2_CLIENT_CREDENTIALS",
                oauth("/empty-token", "AWP_CONNECTION_PEGA_SECRET"))).get("status"));
        server.stop(0);
        assertTrue(saveAndTest(request("/cases", "NONE", Map.of())).toString().contains("Could not connect"));
    }

    @Test
    void callsNothingWhenTheHostIsNotApproved() {
        service = service("other.example");
        assertTrue(saveAndTest(request("/cases", "NONE", Map.of())).toString().contains("AWP_TOOL_REST_ALLOWED_HOSTS"));
        assertTrue(requests.isEmpty());
    }

    @Test
    void rejectsRawSecretsOtherServerSecretsAndOverwriting() {
        assertTrue(error(400, request("/cases", "BASIC", Map.of("username", "awp", "password", "x"))).contains("password"));
        assertTrue(error(400, request("/cases", "BASIC", Map.of("username", "awp", "secretVariable", "DATABASE_PASSWORD")))
                .contains("AWP_CONNECTION_"));
        error(400, request("/cases?x=1", "NONE", Map.of()));
        error(400, new ConnectionRequest("X1", "X", "PEGA", "TEST", "https://user:pw@host", "/", "NONE", Map.of()));
        error(400, new ConnectionRequest("X1", "X", "MOCK", "TEST", "https://host", "/", "NONE", Map.of()));
        service.create(request("/cases", "NONE", Map.of()));
        error(409, request("/cases", "NONE", Map.of()));
    }

    @Test
    void editingClearsTheOldResultAndKeepsTheProvider() {
        saveAndTest(request("/cases", "NONE", Map.of()));
        assertNull(service.update(request("/cases", "NONE", Map.of())).get("lastTest"));
        assertThrows(ResponseStatusException.class, () -> service.update(new ConnectionRequest("PEGA_LENDING", "X",
                "CAMUNDA", "TEST", url, "/", "NONE", Map.of())));
    }
}
