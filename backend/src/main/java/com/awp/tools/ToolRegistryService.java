package com.awp.tools;

import com.awp.registry.ToolDefinitionRepository;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;

@Service
public class ToolRegistryService {
    private final ToolDefinitionRepository repository;
    public ToolRegistryService(ToolDefinitionRepository repository) { this.repository = repository; }
    public List<Map<String, Object>> list() {
        return repository.findAll().stream().map(t -> {
            Map<String, Object> item = new java.util.LinkedHashMap<>(t.getConfiguration());
            item.put("toolId", t.getToolId()); item.put("name", t.getName());
            item.put("description", t.getDescription()); item.put("providerType", t.getProviderType());
            return item;
        }).toList();
    }
}
