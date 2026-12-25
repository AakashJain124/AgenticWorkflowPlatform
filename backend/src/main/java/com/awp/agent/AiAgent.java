package com.awp.agent;

import com.awp.execution.AgentRunContext;
import org.springframework.security.core.Authentication;

public interface AiAgent {
    String respond(String processId, String employeeMessage);
    default String respond(String processId, String employeeMessage, AgentRunContext run,
                           Authentication actor) {
        return respond(processId, employeeMessage);
    }
}
