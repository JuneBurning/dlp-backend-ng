package com.dlp.platform.ueba.api;

import java.util.List;

/** 同类群组（Req 6.4）。 */
public record PeerGroup(String entityId, List<String> members, String reason) {

    public PeerGroup {
        members = members == null ? List.of() : List.copyOf(members);
    }
}
