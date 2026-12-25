package com.awp.conversation;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversation_messages")
public class Message {
    @Id @Column(length = 36) private String id;
    @Column(nullable = false) private String conversationId;
    @Column(nullable = false) private String role;
    @Column(nullable = false, columnDefinition = "text") private String content;
    @Column(nullable = false) private Instant createdAt;
    protected Message() {}
    public Message(String conversationId, String role, String content) {
        this.id = UUID.randomUUID().toString(); this.conversationId = conversationId;
        this.role = role; this.content = content; this.createdAt = Instant.now();
    }
    public String getId() { return id; }
    public String getConversationId() { return conversationId; }
    public String getRole() { return role; }
    public String getContent() { return content; }
    public Instant getCreatedAt() { return createdAt; }
}
