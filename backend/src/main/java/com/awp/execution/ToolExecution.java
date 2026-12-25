package com.awp.execution;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tool_executions")
public class ToolExecution {
    @Id @Column(length = 36) private String id;
    @Column(nullable = false) private String toolId;
    @Column(nullable = false) private String actor;
    @Column(nullable = false) private String status;
    @Column(nullable = false, columnDefinition = "text") private String result;
    @Column(nullable = false) private Instant startedAt;
    protected ToolExecution() {}
    public ToolExecution(String toolId, String actor, String status, String result) {
        this.id = UUID.randomUUID().toString(); this.toolId = toolId; this.actor = actor;
        this.status = status; this.result = result; this.startedAt = Instant.now();
    }
    public String getId() { return id; }
    public String getToolId() { return toolId; }
    public String getActor() { return actor; }
    public String getStatus() { return status; }
    public String getResult() { return result; }
    public Instant getStartedAt() { return startedAt; }
}
