package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.ConsentLinkService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.client.SatusehatClient.ConsentLink;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "National EMR")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/encounters/{encounterId}/consent-link")
public class ConsentLinkController {
    private final ConsentLinkService consentLinks;

    @PostMapping
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<CommonResponse<ConsentLink>> create(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.CREATED, "Consent link created", consentLinks.create(encounterId));
    }
}
