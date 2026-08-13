package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidenceCenterBatchPayload;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidenceCenterBatchResult;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidenceCenterDetail;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidenceCenterListResponse;
import com.dlp.platform.dlp.dlpapi.repository.EvidenceEntity;
import com.dlp.platform.dlp.dlpapi.repository.EvidenceJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 证据中心服务单元测试（JPA 仓库 mock；TenantGuard/JsonSupport/ObjectMapper 真实）。
 */
@ExtendWith(MockitoExtension.class)
class EvidenceCenterServiceTest {

    private static final String TENANT = "t1";
    private static final String OTHER_TENANT = "t2";

    @Mock
    EvidenceJpaRepository repo;

    private TenantGuard guard;
    private JsonSupport json;
    private ObjectMapper mapper;
    private EvidenceCenterService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req"));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        mapper = new ObjectMapper();
        json = new JsonSupport(mapper);
        service = new EvidenceCenterService(repo, guard, json, mapper);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private EvidenceEntity evidence(String id, String severity, String preservationStatus, String tenantId) {
        EvidenceEntity e = new EvidenceEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setTitle("evidence-" + id);
        e.setType("file");
        e.setSource("endpoint");
        e.setSeverity(severity);
        e.setPreservationStatus(preservationStatus);
        e.setHash("hash-" + id);
        e.setSize("1KB");
        e.setOwner("analyst");
        e.setSummary("summary");
        e.setTags("[\"tag1\"]");
        e.setRetention("90d");
        e.setCollectedAt(Instant.parse("2024-01-01T00:00:00Z"));
        e.setCreatedAt(Instant.parse("2024-01-01T00:00:00Z"));
        return e;
    }

    @Test
    void list_filtersByTypeAndComputesStats() {
        EvidenceEntity e1 = evidence("e1", "critical", "preserved", TENANT);
        EvidenceEntity e2 = evidence("e2", "low", "archived", TENANT);
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1, e2));

        EvidenceCenterListResponse resp = service.list(null, "file", null, null, null, 1, 20);
        assertThat(resp.items()).hasSize(2);
        assertThat(resp.total()).isEqualTo(2);
        assertThat(resp.stats().total()).isEqualTo(2L);
        assertThat(resp.stats().preserved()).isEqualTo(1L);
        assertThat(resp.stats().archived()).isEqualTo(1L);
        assertThat(resp.stats().critical()).isEqualTo(1L);

        EvidenceCenterListResponse byPres = service.list(null, null, null, null, "archived", 1, 20);
        assertThat(byPres.items()).hasSize(1);
        assertThat(byPres.items().get(0).id()).isEqualTo("e2");
    }

    @Test
    void list_keywordMatchesTitleOwnerOrSummary() {
        EvidenceEntity e1 = evidence("e1", "critical", "preserved", TENANT);
        e1.setTitle("USB exfil evidence");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e1));
        EvidenceCenterListResponse resp = service.list("USB", null, null, null, null, 1, 20);
        assertThat(resp.items()).hasSize(1);
    }

    @Test
    void list_empty_returnsEmpty() {
        when(repo.findByTenantId(TENANT)).thenReturn(List.of());
        EvidenceCenterListResponse resp = service.list(null, null, null, null, null, 1, 20);
        assertThat(resp.items()).isEmpty();
        assertThat(resp.stats().total()).isZero();
    }

    @Test
    void detail_notFound_throws() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void detail_crossTenant_throws() {
        when(repo.findById("x")).thenReturn(Optional.of(evidence("x", "high", "preserved", OTHER_TENANT)));
        assertThatThrownBy(() -> service.detail("x")).isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void detail_happy_parsesChainPreviewAndLinkedObjects() {
        EvidenceEntity e = evidence("e1", "critical", "preserved", TENANT);
        e.setChainOfCustody("[{\"action\":\"collect\",\"actor\":\"admin\",\"time\":\"2024-01-01T00:00:00Z\"}]");
        e.setControlPoints("[\"point-a\"]");
        e.setPreview("{\"highlights\":[\"hit-1\"],\"lines\":[\"line-1\"]}");
        e.setLinkedObjects("[{\"label\":\"alert\",\"value\":\"a1\",\"route\":\"/alerts/a1\"}]");
        when(repo.findById("e1")).thenReturn(Optional.of(e));

        EvidenceCenterDetail detail = service.detail("e1");

        assertThat(detail.id()).isEqualTo("e1");
        assertThat(detail.chainOfCustody()).hasSize(1);
        assertThat(detail.chainOfCustody().get(0).action()).isEqualTo("collect");
        assertThat(detail.controlPoints()).containsExactly("point-a");
        assertThat(detail.preview().highlights()).containsExactly("hit-1");
        assertThat(detail.preview().lines()).containsExactly("line-1");
        assertThat(detail.linkedObjects()).hasSize(1);
        assertThat(detail.linkedObjects().get(0).value()).isEqualTo("a1");
    }

    @Test
    void detail_withMalformedJson_returnsEmptyLists() {
        EvidenceEntity e = evidence("e1", "critical", "preserved", TENANT);
        e.setChainOfCustody("not-json");
        e.setPreview("not-json");
        e.setLinkedObjects("not-json");
        when(repo.findById("e1")).thenReturn(Optional.of(e));

        EvidenceCenterDetail detail = service.detail("e1");

        assertThat(detail.chainOfCustody()).isEmpty();
        assertThat(detail.preview().highlights()).isEmpty();
        assertThat(detail.linkedObjects()).isEmpty();
    }

    @Test
    void batch_archive_updatesPreservationStatus() {
        EvidenceEntity e = evidence("e1", "high", "preserved", TENANT);
        when(repo.findById("e1")).thenReturn(Optional.of(e));

        EvidenceCenterBatchResult r = service.batch(new EvidenceCenterBatchPayload("archive", List.of("e1"), null));

        assertThat(r.success()).isTrue();
        assertThat(r.count()).isEqualTo(1);
        assertThat(e.getPreservationStatus()).isEqualTo("archived");
        verify(repo).save(e);
    }

    @Test
    void batch_export_updatesStatus() {
        EvidenceEntity e = evidence("e1", "high", "preserved", TENANT);
        when(repo.findById("e1")).thenReturn(Optional.of(e));
        service.batch(new EvidenceCenterBatchPayload("export", List.of("e1"), null));
        assertThat(e.getPreservationStatus()).isEqualTo("exported");
    }

    @Test
    void batch_linkIncident_setsLinkedIncidentId() {
        EvidenceEntity e = evidence("e1", "high", "preserved", TENANT);
        when(repo.findById("e1")).thenReturn(Optional.of(e));
        service.batch(new EvidenceCenterBatchPayload("link-incident", List.of("e1"), "inc-9"));
        assertThat(e.getLinkedIncidentId()).isEqualTo("inc-9");
    }

    @Test
    void batch_nullPayload_rejected() {
        assertThatThrownBy(() -> service.batch(null)).isInstanceOf(ValidationException.class);
    }

    @Test
    void batch_nullIds_rejected() {
        assertThatThrownBy(() -> service.batch(new EvidenceCenterBatchPayload("archive", null, null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void batch_skipsMissingAndReportsCount() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        EvidenceCenterBatchResult r = service.batch(
                new EvidenceCenterBatchPayload("archive", List.of("missing"), null));
        assertThat(r.count()).isZero();
    }

    @Test
    void batch_unknownAction_isNoOpButCounted() {
        EvidenceEntity e = evidence("e1", "high", "preserved", TENANT);
        when(repo.findById("e1")).thenReturn(Optional.of(e));
        EvidenceCenterBatchResult r = service.batch(
                new EvidenceCenterBatchPayload("noop", List.of("e1"), null));
        assertThat(r.count()).isEqualTo(1);
        assertThat(e.getPreservationStatus()).isEqualTo("preserved"); // unchanged
        verify(repo).save(any(EvidenceEntity.class));
    }
}
