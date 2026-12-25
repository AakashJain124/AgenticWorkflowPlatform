package com.awp.documents;

import io.minio.*;
import org.apache.tika.Tika;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.io.ByteArrayInputStream;
import java.util.*;
import com.awp.application.ApplicationRepository;
import com.awp.conversation.ConversationRepository;
import com.awp.registry.ProcessDefinitionRepository;

@Service
public class DocumentService {
    private final MinioClient minio;
    private final DocumentRepository documents;
    private final ApplicationRepository applications;
    private final ConversationRepository conversations;
    private final ProcessDefinitionRepository processes;
    private final long maxBytes;
    private final String bucket;
    public DocumentService(MinioClient minio, DocumentRepository documents, ApplicationRepository applications,
                           ConversationRepository conversations, ProcessDefinitionRepository processes,
                           @Value("${awp.storage.bucket}") String bucket,
                           @Value("${awp.documents.max-bytes:10485760}") long maxBytes) {
        this.minio = minio; this.documents = documents; this.applications = applications;
        this.conversations = conversations; this.processes = processes;
        this.bucket = bucket; this.maxBytes = maxBytes;
    }
    @Transactional
    public Map<String, Object> upload(MultipartFile file, String conversationId, String applicationId,
                                      String documentType, String actor) {
        if (applicationId != null) {
            var app = applications.findById(applicationId).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
            if (!app.getCreatedBy().equals(actor))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Application access denied");
            if (conversationId != null && !Objects.equals(app.getConversationId(), conversationId))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document conversation does not match the application");
            if (documentType != null && !"OTHER".equals(documentType)) {
                var definition = processes.findById(app.getProcessId()).map(p -> p.getDefinition())
                        .orElse(Map.of());
                Object required = definition.get("requiredDocuments");
                if (!(required instanceof List<?> list) || !list.contains(documentType))
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document type is not required by this process");
            }
        }
        if (conversationId != null) {
            var conversation = conversations.findById(conversationId).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found"));
            if (!conversation.getOwner().equals(actor))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Conversation access denied");
        }
        if (file == null || file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A PDF file is required");
        if (file.getSize() > maxBytes) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Document exceeds the configured size limit");
        byte[] bytes;
        try { bytes = file.getBytes(); }
        catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to read uploaded document"); }
        if (bytes.length < 5 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F' || bytes[4] != '-')
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only valid PDF documents are accepted");
        String objectKey = UUID.randomUUID() + ".pdf";
        try {
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build()))
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            minio.putObject(PutObjectArgs.builder().bucket(bucket).object(objectKey)
                    .stream(new ByteArrayInputStream(bytes), (long) bytes.length, -1L)
                    .contentType("application/pdf").build());
            String extracted = new Tika().parseToString(new ByteArrayInputStream(bytes));
            boolean hasText = extracted != null && !extracted.isBlank();
            StoredDocument document = documents.save(new StoredDocument(
                    safeFilename(file.getOriginalFilename()), "application/pdf", bytes.length, objectKey,
                    conversationId, applicationId, documentType == null ? "OTHER" : documentType,
                    hasText ? extracted : "", hasText ? "TEXT_EXTRACTED" : "OCR_REQUIRED"));
            return Map.of("documentId", document.getId(), "filename", document.getFilename(),
                    "contentType", document.getContentType(), "sizeBytes", document.getSizeBytes(),
                    "conversationId", conversationId == null ? "" : conversationId,
                    "applicationId", applicationId == null ? "" : applicationId,
                    "documentType", document.getDocumentType(),
                    "extractionStatus", document.getExtractionStatus(),
                    "textPreview", hasText ? extracted.substring(0, Math.min(1200, extracted.length())) : "",
                    "fieldVerificationStatus", "UNVERIFIED");
        } catch (ResponseStatusException e) { throw e; }
        catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Document storage or text extraction failed");
        }
    }
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String conversationId) {
        return documents.findByConversationId(conversationId).stream().map(d -> Map.<String, Object>of(
                "documentId", d.getId(), "filename", d.getFilename(), "sizeBytes", d.getSizeBytes(),
                "extractionStatus", d.getExtractionStatus(), "createdAt", d.getCreatedAt())).toList();
    }
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listForConversation(String conversationId, String actor) {
        var conversation = conversations.findById(conversationId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found"));
        if (!conversation.getOwner().equals(actor))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Conversation access denied");
        return list(conversationId);
    }
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listForApplication(String applicationId) {
        return documents.findByApplicationId(applicationId).stream().map(d -> Map.<String, Object>of(
                "documentId", d.getId(), "filename", d.getFilename(), "documentType", d.getDocumentType(),
                "extractionStatus", d.getExtractionStatus(), "createdAt", d.getCreatedAt())).toList();
    }
    private String safeFilename(String name) {
        if (name == null || name.isBlank()) return "document.pdf";
        return name.replaceAll("[^A-Za-z0-9._-]", "_").substring(0, Math.min(120, name.length()));
    }
}
