package com.awp.registry;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "tool_definitions")
public class ToolDefinition {
    @Id private String toolId;
    @Column(nullable = false) private String name;
    @Column(nullable = false) private String description;
    @Column(nullable = false) private String providerType;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb") private java.util.Map<String, Object> configuration;
    protected ToolDefinition() {}
    public ToolDefinition(String toolId, String name, String description, String providerType,
                          java.util.Map<String, Object> configuration) {
        this.toolId = toolId; this.name = name; this.description = description;
        this.providerType = providerType; this.configuration = configuration;
    }
    public String getToolId() { return toolId; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getProviderType() { return providerType; }
    public java.util.Map<String, Object> getConfiguration() { return configuration; }
}
