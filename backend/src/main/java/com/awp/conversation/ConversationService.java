package com.awp.conversation;

import com.awp.agent.AiAgent;
import com.awp.execution.AgentActivityService;
import com.awp.execution.AgentRunContext;
import com.awp.registry.ProcessDefinitionRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ConversationService {
    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ProcessDefinitionRepository processes;
    private final ObjectProvider<AiAgent> aiAgent;
    private final AgentActivityService activity;
    private static final Pattern COMPANY = Pattern.compile(
            "(?i)(?:for|of)\\s+([A-Za-z][A-Za-z0-9& .'-]{1,79}?)(?:\\s+(?:using|with|and|application)|[.!?]|$)");
    public ConversationService(ConversationRepository conversations, MessageRepository messages,
                              ProcessDefinitionRepository processes, ObjectProvider<AiAgent> aiAgent,
                              AgentActivityService activity) {
        this.conversations = conversations; this.messages = messages; this.processes = processes;
        this.aiAgent = aiAgent; this.activity = activity;
    }
    @Transactional
    public Map<String, Object> create(String actor, String processId) {
        if (processId != null && !processes.existsById(processId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Process not found");
        Conversation conversation = conversations.save(new Conversation(actor, processId));
        return view(conversation);
    }
    @Transactional(readOnly = true)
    public Map<String, Object> get(String id, String actor) {
        Conversation conversation = owned(id, actor);
        return view(conversation);
    }
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String actor) {
        return conversations.findByOwnerOrderByCreatedAtDesc(actor).stream()
                .map(c -> Map.<String, Object>of("id", c.getId(), "processId",
                        c.getProcessId() == null ? "" : c.getProcessId(), "createdAt", c.getCreatedAt()))
                .toList();
    }
    @Transactional
    public Map<String, Object> addMessage(String id, String actor, String content, String processId) {
        return addMessage(id, actor, content, processId, null);
    }
    @Transactional
    public Map<String, Object> addMessage(String id, String actor, String content, String processId,
                                          Authentication authentication) {
        if (content == null || content.isBlank() || content.length() > 10000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message must contain 1-10000 characters");
        Conversation conversation = owned(id, actor);
        if (processId != null) {
            if (!processes.existsById(processId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Process not found");
            conversation.setProcessId(processId);
        }
        messages.save(new Message(id, "USER", content));
        String selectedProcess = conversation.getProcessId();
        if (selectedProcess == null) selectedProcess = inferProcess(content);
        Map<String, Object> suggested = extractFields(selectedProcess, content);
        AiAgent agent = selectedProcess == null ? null : aiAgent.getIfAvailable();
        String mode = agent == null ? "DEMO_DETERMINISTIC" : "AI";
        AgentRunContext run = selectedProcess == null ? null : activity.startRun(id, actor, mode);
        if (run != null) {
            var definition = processes.findById(selectedProcess).map(p -> p.getDefinition()).orElse(Map.of());
            activity.record(run, "PROCESS_RESOLVED", "SUCCEEDED", "Business process resolved",
                    Map.of("processId", selectedProcess,
                            "capabilities", definition.getOrDefault("capabilities", List.of()),
                            "enabledTools", definition.getOrDefault("enabledTools", List.of())), null, 0);
            activity.record(run, "USER_MESSAGE", "RECEIVED", "Employee message received",
                    Map.of("characters", content.length()), null, 0);
        }
        String response;
        if (selectedProcess == null) {
            response = "I can help prepare an application. Select a business process to get started.";
        } else {
            conversation.setProcessId(selectedProcess);
            String name = processes.findById(selectedProcess).map(p -> p.getName()).orElse(selectedProcess);
            if (agent == null) {
                response = "I identified **" + name + "**. I have prepared unverified suggestions from your message. " +
                        "Please review the extracted fields and add required supporting documents before proposing submission.";
                if (run != null) activity.record(run, "AGENT_RESPONSE", "SUCCEEDED",
                        "Deterministic assistant response prepared", Map.of(), null, 0);
            } else {
                try {
                    response = authentication == null
                            ? agent.respond(selectedProcess, content)
                            : agent.respond(selectedProcess, content, run, authentication);
                } catch (RuntimeException e) {
                    if (run != null) activity.record(run, "RUN_FAILED", "FAILED",
                            "Agent run failed", Map.of("error", e.getClass().getSimpleName()), null, 0);
                    throw e;
                }
            }
        }
        Message answer = messages.save(new Message(id, "ASSISTANT", response));
        if (run != null) activity.record(run, "RUN_COMPLETED", "SUCCEEDED",
                "Agent run completed", Map.of(), null, 0);
        return Map.of("conversationId", id, "assistantMessage", messageView(answer),
                "processId", selectedProcess == null ? "" : selectedProcess,
                "suggestedFields", suggested, "mode", mode);
    }
    @Transactional(readOnly = true)
    public List<Map<String, Object>> activity(String id, String actor) {
        owned(id, actor);
        return activity.list(id);
    }
    private String inferProcess(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("corporate") || lower.contains("onboarding") || lower.contains("company"))
            return "CORPORATE_ONBOARDING";
        if (lower.contains("loan")) return "LOAN_APPLICATION";
        return null;
    }
    private Map<String, Object> extractFields(String processId, String text) {
        if (!"CORPORATE_ONBOARDING".equals(processId)) return Map.of();
        Matcher matcher = COMPANY.matcher(text);
        return matcher.find() ? Map.of("companyName", matcher.group(1).trim()) : Map.of();
    }
    private Map<String, Object> view(Conversation conversation) {
        return Map.of("id", conversation.getId(), "processId",
                conversation.getProcessId() == null ? "" : conversation.getProcessId(),
                "createdAt", conversation.getCreatedAt(),
                "messages", messages.findByConversationIdOrderByCreatedAtAsc(conversation.getId())
                        .stream().map(this::messageView).toList());
    }
    private Map<String, Object> messageView(Message message) {
        return Map.of("id", message.getId(), "role", message.getRole(),
                "content", message.getContent(), "createdAt", message.getCreatedAt());
    }
    private Conversation owned(String id, String actor) {
        Conversation conversation = conversations.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found"));
        if (!conversation.getOwner().equals(actor))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Conversation belongs to another employee");
        return conversation;
    }
}
