CREATE TABLE agent_activity_events (
    id varchar(36) PRIMARY KEY,
    conversation_id varchar(36) NOT NULL REFERENCES conversations(id),
    run_id varchar(36) NOT NULL,
    sequence_number integer NOT NULL,
    iteration integer NOT NULL DEFAULT 0,
    event_type varchar(50) NOT NULL,
    status varchar(20) NOT NULL,
    summary varchar(500) NOT NULL,
    tool_id varchar(120),
    details jsonb NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT uq_agent_activity_run_sequence UNIQUE (run_id, sequence_number)
);
CREATE INDEX idx_agent_activity_conversation_time
    ON agent_activity_events(conversation_id, created_at, sequence_number);

UPDATE process_definitions
SET definition = jsonb_set(definition, '{enabledTools}',
    '["CUSTOMER_SEARCH","COMPANY_REGISTRY_LOOKUP"]'::jsonb, true)
WHERE process_id = 'CORPORATE_ONBOARDING';

UPDATE process_definitions
SET definition = jsonb_set(definition, '{enabledTools}',
    '["CUSTOMER_SEARCH"]'::jsonb, true)
WHERE process_id = 'LOAN_APPLICATION';
