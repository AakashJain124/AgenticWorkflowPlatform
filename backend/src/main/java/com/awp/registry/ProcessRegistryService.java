package com.awp.registry;

import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.List;
import java.util.Map;

@Service
public class ProcessRegistryService {
    private final ProcessDefinitionRepository repository;
    public ProcessRegistryService(ProcessDefinitionRepository repository) { this.repository = repository; }
    public List<Map<String, Object>> list() {
        return repository.findAll().stream().map(p -> Map.<String, Object>of(
                "processId", p.getProcessId(), "name", p.getName(), "description", p.getDescription(),
                "workflowProvider", p.getWorkflowProvider())).toList();
    }
    public Map<String, Object> get(String processId) {
        ProcessDefinition process = repository.findById(processId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Process not found"));
        return process.getDefinition();
    }
}
