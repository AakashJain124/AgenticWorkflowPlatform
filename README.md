# Agentic Workflow Platform (AWP)

AWP is a metadata-driven conversational preparation layer for enterprise workflow applications. Employees can prepare application drafts, upload PDF evidence, search synthetic customer records, review proposed submissions, and send confirmed applications through a provider-neutral workflow gateway. The configured mock provider is runnable without an LLM key.

AWP assists with preparation; it does **not** decide approvals, rejections, authorization, or workflow state. The external workflow provider owns those business decisions.

## Architecture

This MVP is a modular monolith. The agent and UI call platform APIs; only the Workflow Gateway resolves a provider using process metadata. Tools are resolved through registered definitions and implementations, never through arbitrary endpoints from a prompt. The UI exposes an owner-scoped agent activity timeline and an admin-only registry portal.

```mermaid
flowchart LR
  UI[React conversational UI] --> API[Spring Boot REST API]
  API --> CONV[Conversation and demo agent]
  API --> GOV[Policy and proposal services]
  GOV --> APP[Application service]
  API --> TOOLS[Tool Gateway]
  TOOLS --> MOCKS[Mock customer and company services]
  APP --> GW[Workflow Gateway]
  GW --> REG[Process Registry / PostgreSQL]
  GW --> MOCK[Mock workflow provider]
  MOCK --> CASES[(Workflow cases / PostgreSQL)]
  API --> DOC[Document processing / Tika]
  DOC --> MINIO[(MinIO)]
  API --> DB[(PostgreSQL + Flyway)]
```

**Major decisions:** modular monolith; relational process/tool metadata and JSONB business fields; demo authentication uses Spring Security HTTP Basic; actions with workflow consequences require an immutable employee-owned proposal and confirmation; workflow provider stubs return `501` rather than claiming an integration works. See [architecture](docs/architecture.md) and [API contracts](docs/api-contracts.md).

## Technology

- Java 21, Spring Boot 3.5.16, Spring Security, Spring Data JPA, Flyway, Spring AI 1.1.8, Apache Tika 4.3.0
- PostgreSQL 16 and MinIO
- React 19.3, TypeScript 7.1, Vite 8
- Maven; Docker Compose

The selected Spring Boot/Spring AI BOM versions and Java requirements are published on Maven Central. The backend image uses Maven with Temurin 21; local builds require Java 21 and Maven 3.9+.

## Run with Docker Compose

Prerequisites: Docker Engine/Desktop with Compose v2.

```bash
cp .env.example .env
docker compose -f infrastructure/docker-compose.yml up --build
```

- UI: http://localhost:5173
- API: http://localhost:8080
- OpenAPI: http://localhost:8080/swagger-ui.html
- MinIO console: http://localhost:9001

Compose initializes PostgreSQL and Flyway-seeds corporate onboarding, loan application, customer search, and company lookup metadata. Demo users are `employee`, `reviewer`, and `admin`; the default local-only password is `demo`. Set `AWP_DEMO_PASSWORD` before starting to change it. Do not use demo credentials outside a local development environment.

The development UI includes a demo identity switch. Identity is supplied by Spring Security credentials, not by message content. The reviewer account can inspect all applications and run reviewer operations.

Select the `admin` demo identity and open **Admin portal** to manage process requirements, capabilities, enabled tools, and tool definitions. REST tools support GET and POST requests only; configure their exact allowed hostnames with the server-side `AWP_TOOL_REST_ALLOWED_HOSTS` environment variable (comma-separated). The allowlist is empty by default. The portal displays it but cannot change it. REST requests do not forward credentials or follow redirects, and responses are limited to 1 MB with a bounded timeout.

**Workflow connections** in the same portal record where a Pega or Camunda server lives and how to sign in to it, and test that it answers. Connections are stored in PostgreSQL without secrets: each one names an environment variable starting with `AWP_CONNECTION_`, whose value is set on the backend. With Docker Compose, put those variables in a git-ignored `.env.connections` file in the repository root, for example `AWP_CONNECTION_PEGA_LENDING_SECRET=...`, then recreate the backend container. The server host and any token URL host must be listed in `AWP_TOOL_REST_ALLOWED_HOSTS`. Linking a process to a connection stores the choice only; running cases still needs the provider implementation described below.

## Run tests and local development

```bash
cd backend && mvn test
cd ../frontend && npm install && npm test && npm run build
```

For host-based development, start PostgreSQL and MinIO with `docker compose -f infrastructure/docker-compose.yml up -d postgres minio`, then run `AWP_AGENT_MODE=demo mvn spring-boot:run` from `backend` and `npm run dev` from `frontend`. The frontend proxy defaults to `http://localhost:8080`; Compose sets it to `http://backend:8080`.

`/actuator/health` is unauthenticated for local readiness checks.

## Demo flow

1. Choose Corporate Client Onboarding or Loan Application and start a conversation.
2. Enter a request. The deterministic demo agent identifies the process and can suggest a company name from a request such as “Create a corporate onboarding application for ABC Holdings.”
3. Create a draft, review/edit its fields, and attach the required PDF document categories.
4. Use Enterprise lookup to search the synthetic customer system through the registered `CUSTOMER_SEARCH` tool.
5. Review and confirm the proposal. The workflow mock creates the case and advances it to `READY_FOR_REVIEW`.
6. Switch to the reviewer identity to start review and exercise authorized reviewer actions.

Extracted text and suggestions are explicitly unverified. Scanned PDFs are reported as `OCR_REQUIRED`; no OCR provider is bundled.

## Optional LLM mode

The default demo mode requires no API key and uses deterministic process detection. The optional Spring AI OpenAI-compatible chat responder can be enabled with:

```bash
SPRING_PROFILES_ACTIVE=demo,ai AWP_AGENT_MODE=ai OPENAI_API_KEY=... mvn -f backend/pom.xml spring-boot:run
```

Set `OPENAI_MODEL` to select a compatible model. Keep credentials in environment variables or a secret manager. The agent can call only the tools enabled for the selected process; tool calls pass through the same authorization and schema validation gateway and are capped at five per agent run. The activity panel shows process resolution, available capabilities/tools, model request/response phases, and tool inputs/results/errors. It deliberately does not expose model chain-of-thought. The model cannot approve or execute workflow transitions.

For a local Ollama model, start Ollama and pull a model first, then run the backend with its OpenAI-compatible endpoint:

```bash
ollama serve
ollama pull qwen2.5:3b
SPRING_PROFILES_ACTIVE=demo,ai AWP_AGENT_MODE=ai OPENAI_API_KEY=ollama \
  OPENAI_BASE_URL=http://localhost:11434 OPENAI_MODEL=qwen2.5:3b \
  mvn -f backend/pom.xml spring-boot:run
```

## Extend the platform

- **Workflow provider:** implement `WorkflowProvider`, annotate with `@ProviderType(value = "YOUR_ID", name = "Your system", ...)`, add controlled configuration and integration tests, then reference that ID in process metadata. The admin portal lists every annotated provider, so no screen changes are needed; set `ready = false` until it can run cases. The agent does not change. Camunda and Pega implementations in this repository are explicit unconfigured extension points.
- **Provider type as JSON (design only):** `config/providers/*.json` describes a workflow system's calls and statuses. The admin portal's **Provider types** screen lists and edits these files and downloads the result; the backend does not read or run them yet.
- **Tool:** use the admin portal for mock and allowlisted REST definitions. REST allowlists remain deployment-controlled; add a new provider implementation for additional integrations.
- **Business process:** use the admin portal to configure field/document requirements, capabilities, and enabled tools. No process-specific agent code is needed.

Current boundaries and deferred work are listed in [developer guide](docs/developer-guide.md).
