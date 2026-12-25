package com.awp.documents;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "documents")
public class StoredDocument {
    @Id @Column(length = 36) private String id;
    @Column(nullable = false) private String filename;
    @Column(nullable = false) private String contentType;
    @Column(nullable = false) private long sizeBytes;
    @Column(nullable = false) private String objectKey;
    private String conversationId;
    private String applicationId;
    @Column(nullable = false) private String documentType;
    @Column(nullable = false, columnDefinition = "text") private String extractedText;
    @Column(nullable = false) private String extractionStatus;
    @Column(nullable = false) private Instant createdAt;
    protected StoredDocument() {}
    public StoredDocument(String filename, String contentType, long sizeBytes, String objectKey,
                          String conversationId, String applicationId, String documentType,
                          String extractedText, String extractionStatus) {
        this.id = UUID.randomUUID().toString(); this.filename = filename; this.contentType = contentType;
        this.sizeBytes = sizeBytes; this.objectKey = objectKey; this.conversationId = conversationId;
        this.applicationId = applicationId; this.documentType = documentType;
        this.extractedText = extractedText; this.extractionStatus = extractionStatus; this.createdAt = Instant.now();
    }
    public String getId() { return id; }
    public String getFilename() { return filename; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public String getConversationId() { return conversationId; }
    public String getApplicationId() { return applicationId; }
    public String getDocumentType() { return documentType; }
    public String getExtractedText() { return extractedText; }
    public String getExtractionStatus() { return extractionStatus; }
    public Instant getCreatedAt() { return createdAt; }
}
