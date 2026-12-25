package com.awp.registry;

import com.awp.tools.ToolRegistryService;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class RegistryController {
    private final ProcessRegistryService processes;
    private final ToolRegistryService tools;
    public RegistryController(ProcessRegistryService processes, ToolRegistryService tools) {
        this.processes = processes; this.tools = tools;
    }
    @GetMapping("/processes") public List<Map<String, Object>> processes() { return processes.list(); }
    @GetMapping("/processes/{processId}") public Map<String, Object> process(@PathVariable String processId) {
        return processes.get(processId);
    }
    @GetMapping("/tools") public List<Map<String, Object>> tools() { return tools.list(); }
}
