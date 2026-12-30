-- Like processes and tools, the settings are one JSON document. It holds the name of the server environment
-- variable that has the secret, never the secret itself.
CREATE TABLE workflow_connections (
    connection_id varchar(120) PRIMARY KEY,
    name varchar(255) NOT NULL,
    provider_type varchar(40) NOT NULL,
    configuration jsonb NOT NULL,
    last_test jsonb,
    last_tested_at timestamptz,
    lock_version bigint NOT NULL DEFAULT 0
);
