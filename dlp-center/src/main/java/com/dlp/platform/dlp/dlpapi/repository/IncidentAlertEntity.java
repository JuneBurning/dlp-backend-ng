package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.Objects;

/** 事件-告警关联（表 dlp_incident_alerts，复合主键）。 */
@Entity
@Table(name = "dlp_incident_alerts")
@IdClass(IncidentAlertEntity.PK.class)
public class IncidentAlertEntity {

    @Id
    @Column(name = "incident_id", length = 64)
    private String incidentId;

    @Id
    @Column(name = "alert_id", length = 64)
    private String alertId;

    public IncidentAlertEntity() {
    }

    public IncidentAlertEntity(String incidentId, String alertId) {
        this.incidentId = incidentId;
        this.alertId = alertId;
    }

    public String getIncidentId() { return incidentId; }
    public void setIncidentId(String incidentId) { this.incidentId = incidentId; }
    public String getAlertId() { return alertId; }
    public void setAlertId(String alertId) { this.alertId = alertId; }

    /** 复合主键类。 */
    public static class PK implements Serializable {
        private String incidentId;
        private String alertId;

        public PK() {
        }

        public PK(String incidentId, String alertId) {
            this.incidentId = incidentId;
            this.alertId = alertId;
        }

        public String getIncidentId() { return incidentId; }
        public void setIncidentId(String incidentId) { this.incidentId = incidentId; }
        public String getAlertId() { return alertId; }
        public void setAlertId(String alertId) { this.alertId = alertId; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PK pk)) return false;
            return Objects.equals(incidentId, pk.incidentId) && Objects.equals(alertId, pk.alertId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(incidentId, alertId);
        }
    }
}
