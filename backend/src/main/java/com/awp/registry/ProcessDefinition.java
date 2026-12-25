package com.awp.registry;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "process_definitions")
public class ProcessDefinition {
    @Id private String processId;
    @Column(nullable = false) private String name;
    @Column(nullable = false, length = 1000) private String description;
    @Column(nullable = false) private String workflowProvider;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb") private java.util.Map<String, Object> definition;
    protected ProcessDefinition() {}
    public ProcessDefinition(String processId, String name, String description, String workflowProvider,
                             java.util.Map<String, Object> definition) {
        this.processId = processId; this.name = name; this.description = description;
        this.workflowProvider = workflowProvider; this.definition = definition;
    }
    public String getProcessId() { return processId; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getWorkflowProvider() { return workflowProvider; }
    public java.util.Map<String, Object> getDefinition() { return definition; }
    public void update(String name, String description, String workflowProvider,
                       java.util.Map<String, Object> definition) {
        this.name = name;
        this.description = description;
        this.workflowProvider = workflowProvider;
        this.definition = definition;
    }
}
