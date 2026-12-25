package com.awp.execution;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "agent_activity_events",
        uniqueConstraints = @UniqueConstraint(name = "uq_agent_activity_run_sequence",
                columnNames = {"run_id", "sequence_number"}))
public class AgentActivityEvent {
    @Id
    @Column(length = 36)
    private String id;
    @Column(nullable = false, length = 36)
    private String conversationId;
    @Column(nullable = false, length = 36)
    private String runId;
    @Column(nullable = false)
    private int sequenceNumber;
    @Column(nullable = false)
    private int iteration;
    @Column(nullable = false, length = 50)
    private String eventType;
    @Column(nullable = false, length = 20)
    private String status;
    @Column(nullable = false, length = 500)
    private String summary;
    private String toolId;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> details;
    @Column(nullable = false)
    private Instant createdAt;

    protected AgentActivityEvent() {}

    public AgentActivityEvent(AgentRunContext run, int sequenceNumber, int iteration, String eventType,
                              String status, String summary, String toolId, Map<String, Object> details) {
        this.id = UUID.randomUUID().toString();
        this.conversationId = run.conversationId();
        this.runId = run.runId();
        this.sequenceNumber = sequenceNumber;
        this.iteration = iteration;
        this.eventType = eventType;
        this.status = status;
        this.summary = summary;
        this.toolId = toolId;
        this.details = details;
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public String getConversationId() { return conversationId; }
    public String getRunId() { return runId; }
    public int getSequenceNumber() { return sequenceNumber; }
    public int getIteration() { return iteration; }
    public String getEventType() { return eventType; }
    public String getStatus() { return status; }
    public String getSummary() { return summary; }
    public String getToolId() { return toolId; }
    public Map<String, Object> getDetails() { return details; }
    public Instant getCreatedAt() { return createdAt; }
}
