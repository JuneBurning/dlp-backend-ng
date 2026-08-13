package com.dlp.platform.investigation.api;

import com.dlp.platform.common.model.Evidence;

import java.util.List;

/** 证据包（Req 9.6）：含全部被引用证据条目。 */
public record EvidenceBundle(String caseId, List<Evidence> evidence) {

    public EvidenceBundle {
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
    }
}
