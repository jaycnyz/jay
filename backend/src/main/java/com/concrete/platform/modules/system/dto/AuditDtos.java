package com.concrete.platform.modules.system.dto;

import java.time.Instant;

public final class AuditDtos {

    private AuditDtos() {
    }

    public record AuditLogVo(
            Long id,
            Long userId,
            String username,
            Long siteId,
            String module,
            String action,
            String description,
            String requestUri,
            String httpMethod,
            String requestParams,
            String result,
            String errorMessage,
            String ip,
            Long durationMs,
            Instant createdAt
    ) {
    }
}
