package com.awp.conversation;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversations")
public class Conversation {
    @Id @Column(length = 36) private String id;
    private String processId;
    @Column(nullable = false) private String owner;
    @Column(nullable = false) private Instant createdAt;
    protected Conversation() {}
    public Conversation(String owner, String processId) {
        this.id = UUID.randomUUID().toString(); this.owner = owner;
        this.processId = processId; this.createdAt = Instant.now();
    }
    public String getId() { return id; }
    public String getProcessId() { return processId; }
    public String getOwner() { return owner; }
    public Instant getCreatedAt() { return createdAt; }
    public void setProcessId(String processId) { this.processId = processId; }
}
