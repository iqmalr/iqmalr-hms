package org.iqmalr.hms.controller;

import org.iqmalr.hms.constant.OutboxStatus;
import org.iqmalr.hms.entity.OutboxEvent;
import org.iqmalr.hms.service.OutboxService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "SATUSEHAT outbox")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/outbox-events")
@PreAuthorize("hasRole('ADMIN')")
public class OutboxController {
    private final OutboxService outboxService;

    @GetMapping
    public ResponseEntity<CommonResponse<Page<OutboxEvent>>> list(@RequestParam(required = false) OutboxStatus status, Pageable pageable) {
        return CommonResponse.of(HttpStatus.OK, "OK", outboxService.list(status, pageable));
    }

    @PostMapping("/{eventId}/retry")
    public ResponseEntity<CommonResponse<OutboxEvent>> retry(@PathVariable UUID eventId) {
        return CommonResponse.of(HttpStatus.OK, "Event queued for retry", outboxService.retry(eventId));
    }
}
