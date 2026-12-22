package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.AuditLog;
import org.iqmalr.hms.repository.AuditLogRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Audit log")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
public class AuditController {
    private final AuditLogRepository auditLogs;

    @GetMapping
    public ResponseEntity<CommonResponse<Page<AuditLog>>> list(@RequestParam(required = false) String entityType, Pageable pageable) {
        Page<AuditLog> page = entityType == null
                ? auditLogs.findAllByOrderByCreatedAtDesc(pageable)
                : auditLogs.findByEntityTypeOrderByCreatedAtDesc(entityType, pageable);
        return CommonResponse.of(HttpStatus.OK, "OK", page);
    }
}
