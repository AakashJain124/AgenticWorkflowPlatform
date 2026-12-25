package com.awp.execution;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/executions")
public class ExecutionController {
    private final ToolExecutionRepository executions;
    public ExecutionController(ToolExecutionRepository executions) { this.executions = executions; }
    @GetMapping("/{id}")
    public Object get(@PathVariable String id, Authentication auth) {
        ToolExecution execution = executions.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Execution not found"));
        if (!execution.getActor().equals(auth.getName())
                && auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_ADMIN")))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Execution access denied");
        return execution;
    }
}
