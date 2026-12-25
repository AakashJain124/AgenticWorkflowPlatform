package com.awp.audit;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;

public interface WorkflowActionEventRepository extends JpaRepository<WorkflowActionEvent, String> {
    Optional<WorkflowActionEvent> findByIdempotencyKey(String idempotencyKey);
    List<WorkflowActionEvent> findByApplicationIdOrderByOccurredAtAsc(String applicationId);
}
