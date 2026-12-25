package com.awp.audit;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "workflow_action_events")
public class WorkflowActionEvent {
    @Id @Column(length = 36) private String id;
    @Column(nullable = false) private String applicationId;
    @Column(nullable = false) private String action;
    @Column(nullable = false) private String actor;
    @Column(nullable = false) private String fromStatus;
    @Column(nullable = false) private String toStatus;
    @Column(nullable = false, unique = true) private String idempotencyKey;
    @Column(nullable = false) private Instant occurredAt;
    protected WorkflowActionEvent() {}
    public WorkflowActionEvent(String applicationId, String action, String actor, String fromStatus,
                               String toStatus, String idempotencyKey) {
        this.id = UUID.randomUUID().toString(); this.applicationId = applicationId;
        this.action = action; this.actor = actor; this.fromStatus = fromStatus;
        this.toStatus = toStatus; this.idempotencyKey = idempotencyKey;
        this.occurredAt = Instant.now();
    }
    public String getApplicationId() { return applicationId; }
    public String getAction() { return action; }
    public String getActor() { return actor; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getOccurredAt() { return occurredAt; }
}
