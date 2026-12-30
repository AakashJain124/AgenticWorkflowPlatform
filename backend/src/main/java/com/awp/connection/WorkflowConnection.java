package com.awp.connection;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** Where a workflow system lives and how to sign in to it. Holds the name of the secret, never the secret. */
@Entity
@Table(name = "workflow_connections")
public class WorkflowConnection {
    @Id private String connectionId;
    @Column(nullable = false) private String name;
    @Column(nullable = false) private String providerType;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb") private Map<String, Object> configuration;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb") private Map<String, Object> lastTest;
    private Instant lastTestedAt;
    @Version private Long lockVersion;

    protected WorkflowConnection() {}
    public WorkflowConnection(String connectionId, String providerType) {
        this.connectionId = connectionId;
        this.providerType = providerType;
    }

    /** Any change makes the previous test result out of date, so it is cleared. */
    public void update(String name, String environment, String baseUrl, String testPath, String authType,
                       Map<String, Object> authSettings) {
        this.name = name;
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("environment", environment);
        settings.put("baseUrl", baseUrl);
        settings.put("testPath", testPath);
        settings.put("authType", authType);
        settings.put("authSettings", authSettings);
        this.configuration = settings;
        this.lastTest = null;
        this.lastTestedAt = null;
    }

    public void recordTest(Map<String, Object> result, Instant testedAt) {
        this.lastTest = result;
        this.lastTestedAt = testedAt;
    }

    public String getConnectionId() { return connectionId; }
    public String getName() { return name; }
    public String getProviderType() { return providerType; }
    public String getEnvironment() { return text("environment"); }
    public String getBaseUrl() { return text("baseUrl"); }
    public String getTestPath() { return text("testPath"); }
    public String getAuthType() { return text("authType"); }
    @SuppressWarnings("unchecked")
    public Map<String, Object> getAuthSettings() { return (Map<String, Object>) configuration.get("authSettings"); }
    public Map<String, Object> getLastTest() { return lastTest; }
    public Instant getLastTestedAt() { return lastTestedAt; }
    private String text(String key) { return (String) configuration.get(key); }
}
