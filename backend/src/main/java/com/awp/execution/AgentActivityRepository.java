package com.awp.execution;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AgentActivityRepository extends JpaRepository<AgentActivityEvent, String> {
    List<AgentActivityEvent> findByConversationIdOrderByCreatedAtAscSequenceNumberAsc(String conversationId);
}
