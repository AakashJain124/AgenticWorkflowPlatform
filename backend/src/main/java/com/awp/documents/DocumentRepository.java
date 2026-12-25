package com.awp.documents;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface DocumentRepository extends JpaRepository<StoredDocument, String> {
    List<StoredDocument> findByConversationId(String conversationId);
    List<StoredDocument> findByApplicationId(String applicationId);
}
