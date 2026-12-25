package com.awp.workflow;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "mock_workflow_cases")
public class MockWorkflowCase {
    @Id private String id;
    @Column(nullable = false) private String processId;
    @Column(nullable = false) private String status;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb") private java.util.Map<String, Object> fields;
    @Column(nullable = false) private Instant updatedAt;
    @Version @Column(nullable = false) private long lockVersion;
    protected MockWorkflowCase() {}
    public MockWorkflowCase(String id, String processId, java.util.Map<String, Object> fields) {
        this.id = id; this.processId = processId; this.fields = fields;
        this.status = "DRAFT"; this.updatedAt = Instant.now();
    }
    public String getId() { return id; }
    public String getProcessId() { return processId; }
    public String getStatus() { return status; }
    public java.util.Map<String, Object> getFields() { return fields; }
    public void update(java.util.Map<String, Object> fields) { this.fields = fields; this.updatedAt = Instant.now(); }
    public void setStatus(String status) { this.status = status; this.updatedAt = Instant.now(); }
}
