package com.awp.application;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_applications")
public class PlatformApplication {
    @Id @Column(length = 36)
    private String id;
    @Column(nullable = false) private String processId;
    @Column(nullable = false) private String provider;
    @Column(nullable = false) private String status;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb") private java.util.Map<String, Object> fields;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb") private java.util.Map<String, Object> fieldProvenance;
    private String externalReference;
    private String conversationId;
    @Column(nullable = false) private String createdBy;
    @Column(nullable = false) private Instant createdAt;
    @Column(nullable = false) private Instant updatedAt;
    @Column(unique = true) private String idempotencyKey;
    @Version @Column(nullable = false) private long lockVersion;

    protected PlatformApplication() {}
    public PlatformApplication(String processId, String provider, java.util.Map<String, Object> fields,
                               java.util.Map<String, Object> fieldProvenance,
                               String createdBy, String idempotencyKey, String conversationId) {
        this.id = UUID.randomUUID().toString();
        this.processId = processId;
        this.provider = provider;
        this.status = "DRAFT";
        this.fields = fields;
        this.fieldProvenance = fieldProvenance;
        this.createdBy = createdBy;
        this.idempotencyKey = idempotencyKey;
        this.conversationId = conversationId;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }
    public String getId() { return id; }
    public String getProcessId() { return processId; }
    public String getProvider() { return provider; }
    public String getStatus() { return status; }
    public java.util.Map<String, Object> getFields() { return fields; }
    public java.util.Map<String, Object> getFieldProvenance() { return fieldProvenance; }
    public String getExternalReference() { return externalReference; }
    public String getConversationId() { return conversationId; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void update(java.util.Map<String, Object> fields, java.util.Map<String, Object> fieldProvenance) {
        this.fields = fields; this.fieldProvenance = fieldProvenance; this.updatedAt = Instant.now();
    }
    public void setWorkflowResult(String externalReference, String status) {
        this.externalReference = externalReference; this.status = status; this.updatedAt = Instant.now();
    }
}
