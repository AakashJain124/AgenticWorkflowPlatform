package com.awp.execution;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AgentActivityService {
    private final AgentActivityRepository events;

    public AgentActivityService(AgentActivityRepository events) {
        this.events = events;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AgentRunContext startRun(String conversationId, String actor, String mode) {
        AgentRunContext run = new AgentRunContext(UUID.randomUUID().toString(), conversationId, actor);
        recordWithinTransaction(run, "RUN_STARTED", "RUNNING", "Agent run started",
                Map.of("mode", mode), null, 0);
        return run;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AgentRunContext run, String eventType, String status, String summary,
                       Map<String, Object> details, String toolId, int iteration) {
        if (run == null) return;
        recordWithinTransaction(run, eventType, status, summary, details, toolId, iteration);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String conversationId) {
        return events.findByConversationIdOrderByCreatedAtAscSequenceNumberAsc(conversationId).stream()
                .map(event -> Map.<String, Object>ofEntries(
                        Map.entry("id", event.getId()),
                        Map.entry("runId", event.getRunId()),
                        Map.entry("sequenceNumber", event.getSequenceNumber()),
                        Map.entry("iteration", event.getIteration()),
                        Map.entry("eventType", event.getEventType()),
                        Map.entry("status", event.getStatus()),
                        Map.entry("summary", event.getSummary()),
                        Map.entry("toolId", event.getToolId() == null ? "" : event.getToolId()),
                        Map.entry("details", event.getDetails()),
                        Map.entry("createdAt", event.getCreatedAt())))
                .toList();
    }

    private void recordWithinTransaction(AgentRunContext run, String eventType, String status,
                                        String summary, Map<String, Object> details,
                                        String toolId, int iteration) {
        events.save(new AgentActivityEvent(run, run.nextSequence(), iteration, eventType,
                status, summary, toolId, details == null ? Map.of() : details));
    }
}
