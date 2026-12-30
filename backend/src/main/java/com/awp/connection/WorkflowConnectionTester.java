package com.awp.connection;

import com.awp.common.Json;
import com.awp.tools.RestToolPolicy;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import javax.net.ssl.SSLException;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * Checks that a workflow server can be reached and accepts the sign-in details. It only sends a token request and
 * one GET. Remote response bodies and secrets are never included in the result.
 */
@Component
public class WorkflowConnectionTester {
    /** Without a prefix, a connection could send any server secret, such as the database password, to a host. */
    static final String SECRET_VARIABLE_PREFIX = "AWP_CONNECTION_";
    static final String SECRET_VARIABLE_PATTERN = SECRET_VARIABLE_PREFIX + "[A-Z0-9_]{1,100}";
    private static final int MAX_TOKEN_RESPONSE_BYTES = 65_536;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final RestToolPolicy hostPolicy;
    private final Environment environment;
    private final Json json;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public WorkflowConnectionTester(RestToolPolicy hostPolicy, Environment environment, Json json) {
        this.hostPolicy = hostPolicy;
        this.environment = environment;
        this.json = json;
    }

    public Map<String, Object> test(WorkflowConnection connection) {
        List<Map<String, Object>> steps = new ArrayList<>();
        String status;
        try {
            run(connection, steps);
            status = "CONNECTED";
        } catch (StepFailed failure) {
            steps.add(step(failure.step, "FAILED", failure.getMessage()));
            status = failure.signIn ? "SIGN_IN_FAILED" : "FAILED";
        }
        return new LinkedHashMap<>(Map.of("status", status, "steps", steps));
    }

    private void run(WorkflowConnection connection, List<Map<String, Object>> steps) throws StepFailed {
        Map<String, Object> settings = connection.getAuthSettings();
        URI target = approved(connection.getBaseUrl().replaceAll("/+$", "") + connection.getTestPath());
        boolean oauth = "OAUTH2_CLIENT_CREDENTIALS".equals(connection.getAuthType());
        URI tokenUrl = oauth ? approved(text(settings, "tokenUrl")) : null;
        steps.add(step("Host is approved", "OK", tokenUrl == null || tokenUrl.getHost().equals(target.getHost())
                ? target.getHost() : target.getHost() + ", " + tokenUrl.getHost()));

        String authorization = null;
        if (!"NONE".equals(connection.getAuthType())) {
            String secret = secret(text(settings, "secretVariable"));
            steps.add(step("Secret is set on the server", "OK", text(settings, "secretVariable")));
            if (oauth) {
                authorization = "Bearer " + accessToken(tokenUrl, settings, secret);
                steps.add(step("Access token", "OK", "Token received"));
            } else {
                authorization = "Basic " + Base64.getEncoder().encodeToString(
                        (text(settings, "username") + ":" + secret).getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = read(target, authorization);
        steps.add(step("Server responded", "OK", "HTTP " + code + " from " + connection.getTestPath()));
    }

    private URI approved(String url) throws StepFailed {
        try {
            return hostPolicy.requireAllowedEndpoint(url);
        } catch (ResponseStatusException e) {
            throw new StepFailed("Host is approved", URI.create(url).getHost()
                    + " is not in AWP_TOOL_REST_ALLOWED_HOSTS on the server", false);
        }
    }

    private String secret(String variable) throws StepFailed {
        String value = variable.matches(SECRET_VARIABLE_PATTERN) ? environment.getProperty(variable) : null;
        if (value == null || value.isBlank())
            throw new StepFailed("Secret is set on the server", "Set " + variable + " on the backend server", true);
        return value;
    }

    private String accessToken(URI tokenUrl, Map<String, Object> settings, String secret) throws StepFailed {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "client_credentials");
        form.put("client_id", text(settings, "clientId"));
        form.put("client_secret", secret);
        for (String optional : List.of("scope", "audience"))
            if (settings.containsKey(optional)) form.put(optional, text(settings, optional));
        StringJoiner body = new StringJoiner("&");
        form.forEach((name, value) -> body.add(name + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8)));
        HttpResponse<InputStream> response = send("Access token", HttpRequest.newBuilder(tokenUrl)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())));
        int code = response.statusCode();
        try (InputStream stream = response.body()) {
            if (code == 400 || code == 401 || code == 403)
                throw new StepFailed("Access token", "HTTP " + code + ": check the client ID and secret", true);
            if (code != 200) throw new StepFailed("Access token", "HTTP " + code + ": check the token URL", false);
            Object token = json.map(new String(stream.readNBytes(MAX_TOKEN_RESPONSE_BYTES), StandardCharsets.UTF_8))
                    .get("access_token");
            // Anything outside this set is not a bearer token and could not be sent in a header.
            if (token instanceof String value && value.matches("[\\x21-\\x7E]+")) return value;
        } catch (IOException | RuntimeException e) {
            // Handled below: the answer was not a usable token response.
        }
        throw new StepFailed("Access token", "The token URL did not return an access token", false);
    }

    private int read(URI target, String authorization) throws StepFailed {
        HttpRequest.Builder request = HttpRequest.newBuilder(target).GET();
        if (authorization != null) request.header("Authorization", authorization);
        HttpResponse<InputStream> response = send("Server responded", request);
        try { response.body().close(); } catch (IOException ignored) { /* The body is not needed. */ }
        int code = response.statusCode();
        if (code == 401 || code == 403)
            throw new StepFailed("Server responded", "HTTP " + code + ": the server refused the sign-in", true);
        if (code >= 300 && code < 400)
            throw new StepFailed("Server responded", "HTTP " + code + ": the server redirected instead of answering", false);
        if (code < 200 || code >= 300)
            throw new StepFailed("Server responded", "HTTP " + code + ": check the server URL and test path", false);
        return code;
    }

    private HttpResponse<InputStream> send(String step, HttpRequest.Builder request) throws StepFailed {
        try {
            return httpClient.send(request.timeout(TIMEOUT).header("Accept", "application/json").build(),
                    HttpResponse.BodyHandlers.ofInputStream());
        } catch (HttpTimeoutException e) {
            throw new StepFailed(step, "The server did not answer in time", false);
        } catch (SSLException e) {
            throw new StepFailed(step, "Secure connection failed: check the server's certificate", false);
        } catch (ConnectException e) {
            throw new StepFailed(step, "Could not connect: check the address and that the server is running", false);
        } catch (IOException e) {
            throw new StepFailed(step, "The connection was interrupted", false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new StepFailed(step, "The test was interrupted", false);
        }
    }

    private static String text(Map<String, Object> settings, String name) {
        return String.valueOf(settings.get(name));
    }

    private static Map<String, Object> step(String name, String status, String detail) {
        Map<String, Object> step = new LinkedHashMap<>();
        step.put("name", name);
        step.put("status", status);
        step.put("detail", detail);
        return step;
    }

    private static final class StepFailed extends Exception {
        private final String step;
        private final boolean signIn;
        StepFailed(String step, String message, boolean signIn) {
            super(message);
            this.step = step;
            this.signIn = signIn;
        }
    }
}
