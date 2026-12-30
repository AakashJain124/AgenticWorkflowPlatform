package com.awp.connection;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/connections")
@PreAuthorize("hasRole('ADMIN')")
public class WorkflowConnectionController {
    private final WorkflowConnectionService connections;

    public WorkflowConnectionController(WorkflowConnectionService connections) {
        this.connections = connections;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return connections.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@Valid @RequestBody ConnectionRequest request) {
        return connections.create(request);
    }

    @PutMapping("/{connectionId}")
    public Map<String, Object> update(@PathVariable String connectionId,
                                      @Valid @RequestBody ConnectionRequest request) {
        if (!connectionId.equals(request.connectionId()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Connection ID cannot be changed");
        return connections.update(request);
    }

    /** Runs a read-only check against the saved connection and records the result. */
    @PostMapping("/{connectionId}/test")
    public Map<String, Object> test(@PathVariable String connectionId) {
        return connections.test(connectionId);
    }

    public record ConnectionRequest(
            @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{1,119}") String connectionId,
            @NotBlank @Size(max = 255) String name,
            @NotBlank String providerType,
            @NotBlank String environment,
            @NotBlank @Size(max = 1000) String baseUrl,
            @NotBlank @Size(max = 500) String testPath,
            @NotBlank String authType,
            @NotNull Map<String, Object> authSettings) {}
}
