package com.awp.conversation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/conversations")
@PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
public class ConversationController {
    private final ConversationService service;
    public ConversationController(ConversationService service) { this.service = service; }
    @PostMapping public Map<String, Object> create(@RequestBody(required = false) CreateConversation request,
                                                   Authentication auth) {
        return service.create(auth.getName(), request == null ? null : request.processId());
    }
    @GetMapping public List<Map<String, Object>> list(Authentication auth) { return service.list(auth.getName()); }
    @GetMapping("/{id}") public Map<String, Object> get(@PathVariable String id, Authentication auth) {
        return service.get(id, auth.getName());
    }
    @GetMapping("/{id}/activity") public List<Map<String, Object>> activity(@PathVariable String id,
                                                                             Authentication auth) {
        return service.activity(id, auth.getName());
    }
    @PostMapping("/{id}/messages") public Map<String, Object> message(@PathVariable String id,
            @Valid @RequestBody MessageRequest request, Authentication auth) {
        return service.addMessage(id, auth.getName(), request.content(), request.processId(), auth);
    }
    public record CreateConversation(String processId) {}
    public record MessageRequest(@NotBlank @Size(max = 10000) String content, String processId) {}
}
