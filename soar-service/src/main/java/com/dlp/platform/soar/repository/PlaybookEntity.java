package com.dlp.platform.soar.repository;

import com.dlp.platform.soar.domain.Playbook;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.List;

/** Playbook JPA 实体（表 soar_playbooks）。steps 存 JSON TEXT。 */
@Entity
@Table(name = "soar_playbooks")
public class PlaybookEntity {

    @Id
    @Column(name = "playbook_id", length = 64)
    private String playbookId;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", length = 256)
    private String name;

    @Column(name = "steps", columnDefinition = "TEXT")
    private String steps;

    public PlaybookEntity() {
    }

    public static PlaybookEntity of(Playbook p, ObjectMapper mapper) {
        PlaybookEntity e = new PlaybookEntity();
        e.playbookId = p.playbookId();
        e.tenantId = p.tenantId();
        e.name = p.name();
        try {
            e.steps = mapper.writeValueAsString(p.steps());
        } catch (Exception ex) {
            e.steps = "[]";
        }
        return e;
    }

    public Playbook toDomain(ObjectMapper mapper) {
        List<Playbook.PlaybookStep> s;
        try {
            s = mapper.readValue(steps == null ? "[]" : steps, new TypeReference<>() {
            });
        } catch (Exception ex) {
            s = List.of();
        }
        return new Playbook(playbookId, tenantId, name, s);
    }

    public String getPlaybookId() { return playbookId; }
    public void setPlaybookId(String playbookId) { this.playbookId = playbookId; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSteps() { return steps; }
    public void setSteps(String steps) { this.steps = steps; }
}
