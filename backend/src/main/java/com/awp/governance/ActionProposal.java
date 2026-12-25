package com.awp.governance;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "action_proposals")
public class ActionProposal {
    @Id @Column(length = 36) private String id;
    @Column(nullable = false) private String applicationId;
    @Column(nullable = false) private String owner;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb") private java.util.Map<String, Object> proposedFields;
    @Column(nullable = false) private String action;
    @Column(nullable = false) private String status;
    @Column(nullable = false) private Instant createdAt;
    private String confirmedBy;
    private Instant confirmedAt;
    @Column(nullable = false) private int version;
    @Version @Column(nullable = false) private long lockVersion;
    protected ActionProposal() {}
    public ActionProposal(String applicationId, String owner, java.util.Map<String, Object> proposedFields, String action) {
        this.id = UUID.randomUUID().toString(); this.applicationId = applicationId; this.owner = owner;
        this.proposedFields = proposedFields; this.action = action; this.status = "PENDING";
        this.createdAt = Instant.now(); this.version = 1;
    }
    public String getId() { return id; }
    public String getApplicationId() { return applicationId; }
    public String getOwner() { return owner; }
    public java.util.Map<String, Object> getProposedFields() { return proposedFields; }
    public String getAction() { return action; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public String getConfirmedBy() { return confirmedBy; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public int getVersion() { return version; }
    public void confirm(String actor) { this.status = "CONFIRMED"; this.confirmedBy = actor; this.confirmedAt = Instant.now(); }
    public void executed() { this.status = "EXECUTED"; }
    public void failed() { this.status = "FAILED"; }
    public void reject() { this.status = "REJECTED"; }
}
