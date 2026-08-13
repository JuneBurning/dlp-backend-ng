package com.dlp.platform.soar.repository;

import com.dlp.platform.soar.domain.Action;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.List;

/** Action JPA 实体（表 soar_actions）。required_params 存 JSON TEXT。 */
@Entity
@Table(name = "soar_actions")
public class ActionEntity {

    @Id
    @Column(name = "action_id", length = 64)
    private String actionId;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", length = 256)
    private String name;

    @Column(name = "required_params", columnDefinition = "TEXT")
    private String requiredParams;

    @Column(name = "fail_first_n", nullable = false)
    private Integer failFirstN;

    @Column(name = "permanent_fail", nullable = false)
    private Boolean permanentFail;

    public ActionEntity() {
    }

    public static ActionEntity of(Action a, ObjectMapper mapper) {
        ActionEntity e = new ActionEntity();
        e.actionId = a.actionId();
        e.tenantId = a.tenantId();
        e.name = a.name();
        try {
            e.requiredParams = mapper.writeValueAsString(a.requiredParams());
        } catch (Exception ex) {
            e.requiredParams = "[]";
        }
        e.failFirstN = a.failFirstN();
        e.permanentFail = a.permanentFail();
        return e;
    }

    public Action toDomain(ObjectMapper mapper) {
        List<String> rp;
        try {
            rp = mapper.readValue(requiredParams == null ? "[]" : requiredParams, new TypeReference<>() {
            });
        } catch (Exception ex) {
            rp = List.of();
        }
        return new Action(actionId, tenantId, name, rp,
                failFirstN == null ? 0 : failFirstN, Boolean.TRUE.equals(permanentFail));
    }

    public String getActionId() { return actionId; }
    public void setActionId(String actionId) { this.actionId = actionId; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRequiredParams() { return requiredParams; }
    public void setRequiredParams(String requiredParams) { this.requiredParams = requiredParams; }
    public Integer getFailFirstN() { return failFirstN; }
    public void setFailFirstN(Integer failFirstN) { this.failFirstN = failFirstN; }
    public Boolean getPermanentFail() { return permanentFail; }
    public void setPermanentFail(Boolean permanentFail) { this.permanentFail = permanentFail; }
}
