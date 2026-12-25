package com.awp.tools;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/tools")
public class ToolController {
    private final ToolExecutionService execution;
    public ToolController(ToolExecutionService execution) { this.execution = execution; }
    @PostMapping("/{toolId}/execute")
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public Map<String, Object> execute(@PathVariable String toolId, @Valid @RequestBody ToolRequest request,
                                       Authentication auth) {
        return execution.execute(toolId, request.input(), auth, request.conversationId());
    }
    public record ToolRequest(@NotNull Map<String, Object> input, String conversationId) {}
}
