package com.awp.tools;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.Arrays;
import java.util.Set;
import java.util.Locale;
import java.util.stream.Collectors;

@Component
public class RestToolPolicy {
    private final Set<String> allowedHosts;

    public RestToolPolicy(@Value("${awp.tools.rest.allowed-hosts:}") String allowedHosts) {
        this.allowedHosts = Arrays.stream(allowedHosts.split(","))
                .map(String::trim)
                .filter(host -> !host.isEmpty())
                .map(host -> host.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    public Set<String> allowedHosts() {
        return allowedHosts;
    }

    public URI parseEndpoint(String endpoint) {
        try {
            URI uri = URI.create(endpoint);
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException();
            }
            return uri;
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "REST tool endpoint must be an absolute HTTP(S) URL without credentials, query, or fragment");
        }
    }

    public URI requireAllowedEndpoint(String endpoint) {
        URI uri = parseEndpoint(endpoint);
        if (!allowedHosts.contains(uri.getHost().toLowerCase(Locale.ROOT))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "REST tool host is not on the server allowlist");
        }
        return uri;
    }
}
