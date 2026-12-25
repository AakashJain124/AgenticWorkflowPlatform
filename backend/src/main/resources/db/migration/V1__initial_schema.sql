CREATE TABLE process_definitions (
    process_id varchar(120) PRIMARY KEY,
    name varchar(255) NOT NULL,
    description varchar(1000) NOT NULL,
    workflow_provider varchar(40) NOT NULL,
    definition jsonb NOT NULL
);

CREATE TABLE tool_definitions (
    tool_id varchar(120) PRIMARY KEY,
    name varchar(255) NOT NULL,
    description varchar(1000) NOT NULL,
    provider_type varchar(40) NOT NULL,
    configuration jsonb NOT NULL
);

CREATE TABLE conversations (
    id varchar(36) PRIMARY KEY,
    process_id varchar(120),
    owner varchar(255) NOT NULL,
    created_at timestamptz NOT NULL
);
CREATE INDEX idx_conversations_owner_created ON conversations(owner, created_at DESC);

CREATE TABLE conversation_messages (
    id varchar(36) PRIMARY KEY,
    conversation_id varchar(36) NOT NULL REFERENCES conversations(id),
    role varchar(20) NOT NULL,
    content text NOT NULL,
    created_at timestamptz NOT NULL
);
CREATE INDEX idx_messages_conversation_created ON conversation_messages(conversation_id, created_at);

CREATE TABLE platform_applications (
    id varchar(36) PRIMARY KEY,
    process_id varchar(120) NOT NULL REFERENCES process_definitions(process_id),
    provider varchar(40) NOT NULL,
    status varchar(80) NOT NULL,
    fields jsonb NOT NULL,
    field_provenance jsonb NOT NULL,
    external_reference varchar(255),
    conversation_id varchar(36) REFERENCES conversations(id),
    created_by varchar(255) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    idempotency_key varchar(255) UNIQUE,
    lock_version bigint NOT NULL DEFAULT 0
);

CREATE TABLE mock_workflow_cases (
    id varchar(36) PRIMARY KEY,
    process_id varchar(120) NOT NULL,
    status varchar(80) NOT NULL,
    fields jsonb NOT NULL,
    updated_at timestamptz NOT NULL,
    lock_version bigint NOT NULL DEFAULT 0
);

CREATE TABLE workflow_action_events (
    id varchar(36) PRIMARY KEY,
    application_id varchar(36) NOT NULL REFERENCES mock_workflow_cases(id),
    action varchar(80) NOT NULL,
    actor varchar(255) NOT NULL,
    from_status varchar(80) NOT NULL,
    to_status varchar(80) NOT NULL,
    idempotency_key varchar(255) NOT NULL UNIQUE,
    occurred_at timestamptz NOT NULL
);
CREATE INDEX idx_workflow_events_app_time ON workflow_action_events(application_id, occurred_at);

CREATE TABLE action_proposals (
    id varchar(36) PRIMARY KEY,
    application_id varchar(36) NOT NULL REFERENCES platform_applications(id),
    owner varchar(255) NOT NULL,
    proposed_fields jsonb NOT NULL,
    action varchar(80) NOT NULL,
    status varchar(30) NOT NULL,
    created_at timestamptz NOT NULL,
    confirmed_by varchar(255),
    confirmed_at timestamptz,
    version integer NOT NULL,
    lock_version bigint NOT NULL DEFAULT 0
);

CREATE TABLE tool_executions (
    id varchar(36) PRIMARY KEY,
    tool_id varchar(120) NOT NULL REFERENCES tool_definitions(tool_id),
    actor varchar(255) NOT NULL,
    status varchar(30) NOT NULL,
    result text NOT NULL,
    started_at timestamptz NOT NULL
);

CREATE TABLE documents (
    id varchar(36) PRIMARY KEY,
    filename varchar(255) NOT NULL,
    content_type varchar(100) NOT NULL,
    size_bytes bigint NOT NULL,
    object_key varchar(255) NOT NULL UNIQUE,
    conversation_id varchar(36) REFERENCES conversations(id),
    application_id varchar(36) REFERENCES platform_applications(id),
    document_type varchar(80) NOT NULL,
    extracted_text text NOT NULL,
    extraction_status varchar(30) NOT NULL,
    created_at timestamptz NOT NULL
);
CREATE INDEX idx_documents_conversation ON documents(conversation_id);
CREATE INDEX idx_documents_application ON documents(application_id);

INSERT INTO process_definitions(process_id, name, description, workflow_provider, definition) VALUES
('CORPORATE_ONBOARDING', 'Corporate Client Onboarding',
 'Prepare a corporate customer onboarding application for human review.', 'MOCK',
 '{"processId":"CORPORATE_ONBOARDING","name":"Corporate Client Onboarding","description":"Prepare a corporate customer onboarding application for human review.","workflowProvider":"MOCK","requiredFields":[{"name":"companyName","label":"Company name","type":"string","required":true},{"name":"registrationNumber","label":"Registration number","type":"string","required":true},{"name":"registeredAddress","label":"Registered address","type":"string","required":true},{"name":"directors","label":"Directors","type":"string","required":true},{"name":"beneficialOwners","label":"Beneficial owners","type":"string","required":true}],"optionalFields":[],"requiredDocuments":["COMPANY_REGISTRATION","OWNERSHIP_STRUCTURE"],"capabilities":["CREATE_APPLICATION","UPDATE_APPLICATION","SUBMIT_FOR_REVIEW"],"humanReviewRequired":true}'),
('LOAN_APPLICATION', 'Loan Application',
 'Prepare an individual loan application for human review.', 'MOCK',
 '{"processId":"LOAN_APPLICATION","name":"Loan Application","description":"Prepare an individual loan application for human review.","workflowProvider":"MOCK","requiredFields":[{"name":"applicantName","label":"Applicant name","type":"string","required":true},{"name":"loanAmount","label":"Loan amount","type":"number","required":true},{"name":"employmentStatus","label":"Employment status","type":"string","required":true},{"name":"monthlyIncome","label":"Monthly income","type":"number","required":true}],"optionalFields":[],"requiredDocuments":["IDENTITY_DOCUMENT","INCOME_EVIDENCE"],"capabilities":["CREATE_APPLICATION","UPDATE_APPLICATION","SUBMIT_FOR_REVIEW"],"humanReviewRequired":true}');

INSERT INTO tool_definitions(tool_id, name, description, provider_type, configuration) VALUES
('CUSTOMER_SEARCH', 'Search customer', 'Find matching existing customer records.', 'MOCK_API',
 '{"permission":"CUSTOMER_READ","inputSchema":{"query":"string"},"outputSchema":{"matches":"array"},"confirmationRequired":false,"timeoutMillis":3000}'),
('COMPANY_REGISTRY_LOOKUP', 'Company registry lookup', 'Look up a company by registration number.', 'MOCK_API',
 '{"permission":"COMPANY_READ","inputSchema":{"registrationNumber":"string"},"outputSchema":{"found":"boolean","company":"object","registrationNumber":"string"},"confirmationRequired":false,"timeoutMillis":3000}');
