package com.awp.conversation;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ConversationRepository extends JpaRepository<Conversation, String> {
    List<Conversation> findByOwnerOrderByCreatedAtDesc(String owner);
}
