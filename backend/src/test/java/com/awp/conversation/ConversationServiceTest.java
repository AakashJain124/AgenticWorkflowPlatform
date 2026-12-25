package com.awp.conversation;

import com.awp.agent.AiAgent;
import com.awp.execution.AgentActivityService;
import com.awp.registry.ProcessDefinitionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConversationServiceTest {
    @Test
    void reportsAiModeWhenTheConfiguredAgentResponds() {
        var conversations = mock(ConversationRepository.class);
        var messages = mock(MessageRepository.class);
        var processes = mock(ProcessDefinitionRepository.class);
        var agent = mock(AiAgent.class);
        ObjectProvider<AiAgent> agentProvider = new ObjectProvider<>() {
            @Override
            public AiAgent getObject() {
                return agent;
            }

            @Override
            public AiAgent getIfAvailable() {
                return agent;
            }
        };
        var conversation = new Conversation("employee", "CORPORATE_ONBOARDING");
        when(conversations.findById(conversation.getId())).thenReturn(Optional.of(conversation));
        when(processes.findById("CORPORATE_ONBOARDING")).thenReturn(Optional.empty());
        when(messages.save(any(Message.class))).thenAnswer(call -> call.getArgument(0));
        when(agent.respond("CORPORATE_ONBOARDING", "Help me prepare this.")).thenReturn("LLM response");

        var activity = mock(AgentActivityService.class);
        var service = new ConversationService(conversations, messages, processes, agentProvider, activity);
        var result = service.addMessage(conversation.getId(), "employee", "Help me prepare this.", null);

        assertEquals("AI", result.get("mode"));
        assertEquals("LLM response", ((java.util.Map<?, ?>) result.get("assistantMessage")).get("content"));
        verify(agent).respond("CORPORATE_ONBOARDING", "Help me prepare this.");
    }
}
