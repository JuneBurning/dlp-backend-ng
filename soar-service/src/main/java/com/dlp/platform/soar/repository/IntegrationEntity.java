package com.dlp.platform.soar.repository;

import com.dlp.platform.soar.domain.Integration;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Map;

/** Integration JPA 实体（表 soar_integrations）。config 存 JSON TEXT。 */
@Entity
@Table(name = "soar_integrations")
public class IntegrationEntity {

    @Id
    @Column(name = "integration_id", length = 64)
    private String integrationId;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", length = 256)
    private String name;

    @Column(name = "config", columnDefinition = "TEXT")
    private String config;

    public IntegrationEntity() {
    }

    public static IntegrationEntity of(Integration i, ObjectMapper mapper) {
        IntegrationEntity e = new IntegrationEntity();
        e.integrationId = i.integrationId();
        e.tenantId = i.tenantId();
        e.name = i.name();
        try {
            e.config = mapper.writeValueAsString(i.config());
        } catch (Exception ex) {
            e.config = "{}";
        }
        return e;
    }

    public Integration toDomain(ObjectMapper mapper) {
        Map<String, Object> c;
        try {
            c = mapper.readValue(config == null ? "{}" : config, new TypeReference<>() {
            });
        } catch (Exception ex) {
            c = Map.of();
        }
        return new Integration(integrationId, tenantId, name, c);
    }

    public String getIntegrationId() { return integrationId; }
    public void setIntegrationId(String integrationId) { this.integrationId = integrationId; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getConfig() { return config; }
    public void setConfig(String config) { this.config = config; }
}
