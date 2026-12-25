package com.awp.integration;

import com.awp.application.ApplicationService;
import com.awp.audit.WorkflowActionEventRepository;
import com.awp.conversation.ConversationService;
import com.awp.documents.DocumentRepository;
import com.awp.documents.StoredDocument;
import com.awp.governance.ProposalService;
import com.awp.tools.ToolExecutionService;
import com.awp.workflow.WorkflowGateway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers(disabledWithoutDocker = true)
class MainWorkflowIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired ConversationService conversations;
    @Autowired ApplicationService applications;
    @Autowired ProposalService proposals;
    @Autowired DocumentRepository documents;
    @Autowired ToolExecutionService tools;
    @Autowired WorkflowGateway workflow;
    @Autowired WorkflowActionEventRepository actionEvents;

    @Test
    void employeePreparesConfirmsAndReviewerAdvancesTheSameProviderNeutralCase() {
        Map<String, Object> conversation = conversations.create("employee", "CORPORATE_ONBOARDING");
        String conversationId = conversation.get("id").toString();
        var message = conversations.addMessage(conversationId, "employee",
                "Create a corporate onboarding application for ABC Holdings.", null);
        assertEquals("ABC Holdings", ((Map<?, ?>) message.get("suggestedFields")).get("companyName"));

        Map<String, Object> fields = Map.of(
                "companyName", "ABC Holdings",
                "registrationNumber", "REG-123456",
                "registeredAddress", "100 Example Street",
                "directors", "Taylor Example",
                "beneficialOwners", "Taylor Example");
        var draft = applications.create("CORPORATE_ONBOARDING", fields, "employee", "flow-1", conversationId);
        documents.save(new StoredDocument("registration.pdf", "application/pdf", 1024, "reg-test.pdf",
                conversationId, draft.getId(), "COMPANY_REGISTRATION", "Synthetic registration data", "TEXT_EXTRACTED"));
        documents.save(new StoredDocument("ownership.pdf", "application/pdf", 1024, "owners-test.pdf",
                conversationId, draft.getId(), "OWNERSHIP_STRUCTURE", "Synthetic ownership data", "TEXT_EXTRACTED"));

        var employee = new UsernamePasswordAuthenticationToken("employee", "x",
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        assertEquals("SUCCEEDED", tools.execute("CUSTOMER_SEARCH", Map.of("query", "ABC Holdings"), employee)
                .get("executionStatus"));

        var proposal = proposals.create(draft.getId(), fields, "employee");
        assertEquals("EXECUTED", proposals.confirm(proposal.getId(), "employee").getStatus());
        assertEquals("READY_FOR_REVIEW", applications.get(draft.getId()).getStatus());
        assertEquals("READY_FOR_REVIEW", workflow.get("CORPORATE_ONBOARDING", draft.getId()).status());

        applications.reviewerAction(draft.getId(), "START_REVIEW", "reviewer", "REVIEWER");
        applications.reviewerAction(draft.getId(), "APPROVE", "reviewer", "REVIEWER");
        assertEquals("APPROVED", applications.get(draft.getId()).getStatus());
        assertEquals(3, actionEvents.count());
        assertEquals(draft.getId(),
                applications.create("CORPORATE_ONBOARDING", fields, "employee", "flow-1", conversationId).getId());
    }
}
