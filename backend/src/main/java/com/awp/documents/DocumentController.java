package com.awp.documents;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.Map;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {
    private final DocumentService service;
    public DocumentController(DocumentService service) { this.service = service; }
    @PostMapping("/upload")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    public Map<String, Object> upload(@RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String conversationId,
            @RequestParam(required = false) String applicationId,
            @RequestParam(required = false) String documentType, Authentication auth) {
        return service.upload(file, conversationId, applicationId, documentType, auth.getName());
    }
    @GetMapping
    @PreAuthorize("hasAnyRole('EMPLOYEE','REVIEWER','ADMIN')")
    public Object list(@RequestParam String conversationId, Authentication auth) {
        return service.listForConversation(conversationId, auth.getName());
    }
}
