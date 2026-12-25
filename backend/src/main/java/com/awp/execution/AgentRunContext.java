package com.awp.execution;

import java.util.concurrent.atomic.AtomicInteger;

public final class AgentRunContext {
    private final String runId;
    private final String conversationId;
    private final String actor;
    private final AtomicInteger sequence = new AtomicInteger();
    private final AtomicInteger toolCalls = new AtomicInteger();

    public AgentRunContext(String runId, String conversationId, String actor) {
        this.runId = runId;
        this.conversationId = conversationId;
        this.actor = actor;
    }

    public String runId() { return runId; }
    public String conversationId() { return conversationId; }
    public String actor() { return actor; }
    public int nextSequence() { return sequence.incrementAndGet(); }
    public int nextToolCall() { return toolCalls.incrementAndGet(); }
}
