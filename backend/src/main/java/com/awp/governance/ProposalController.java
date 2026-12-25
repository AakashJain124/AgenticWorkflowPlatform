package com.awp.governance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/action-proposals")
public class ProposalController {
    private final ProposalService service;
    public ProposalController(ProposalService service) { this.service = service; }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public Map<String, Object> create(@Valid @RequestBody CreateRequest request, Authentication auth) {
        return view(service.create(request.applicationId(), request.fields(), auth.getName()));
    }
    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public Map<String, Object> confirm(@PathVariable String id, Authentication auth) {
        return view(service.confirm(id, auth.getName()));
    }
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public Map<String, Object> reject(@PathVariable String id, Authentication auth) {
        return view(service.reject(id, auth.getName()));
    }
    private Map<String, Object> view(ActionProposal p) {
        return Map.of("id", p.getId(), "applicationId", p.getApplicationId(), "action", p.getAction(),
                "status", p.getStatus(), "version", p.getVersion(), "createdAt", p.getCreatedAt(),
                "confirmedBy", p.getConfirmedBy() == null ? "" : p.getConfirmedBy());
    }
    public record CreateRequest(@NotBlank String applicationId, Map<String, Object> fields) {}
}
