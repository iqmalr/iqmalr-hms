package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.Addendum;
import org.iqmalr.hms.entity.ProgressNote;
import org.iqmalr.hms.model.request.ProgressNoteRequest;
import org.iqmalr.hms.entity.VitalSign;
import org.iqmalr.hms.service.NoteService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.request.AddendumRequest;
import org.iqmalr.hms.model.request.NoteRequest;
import org.iqmalr.hms.model.response.NoteResponse;
import org.iqmalr.hms.model.request.VitalSignRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Medical record")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class NoteController {
    private static final String CLINICAL = "hasAnyRole('NURSE', 'DOCTOR')";
    private static final String DOCTOR = "hasRole('DOCTOR')";

    private final NoteService noteService;

    @PostMapping("/encounters/{encounterId}/vital-signs")
    @PreAuthorize(CLINICAL)
    public ResponseEntity<CommonResponse<VitalSign>> recordVitalSign(@PathVariable UUID encounterId, @Valid @RequestBody VitalSignRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Vital signs recorded", noteService.recordVitalSign(encounterId, request));
    }

    @GetMapping("/encounters/{encounterId}/vital-signs")
    @PreAuthorize(CLINICAL)
    public ResponseEntity<CommonResponse<List<VitalSign>>> vitalSigns(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", noteService.vitalSigns(encounterId));
    }

    @PostMapping("/encounters/{encounterId}/progress-notes")
    @PreAuthorize(CLINICAL)
    public ResponseEntity<CommonResponse<ProgressNote>> addProgressNote(@PathVariable UUID encounterId, @Valid @RequestBody ProgressNoteRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Progress note added", noteService.addProgressNote(encounterId, request));
    }

    @GetMapping("/encounters/{encounterId}/progress-notes")
    @PreAuthorize(CLINICAL)
    public ResponseEntity<CommonResponse<List<ProgressNote>>> progressNotes(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", noteService.progressNotes(encounterId));
    }

    @PutMapping("/encounters/{encounterId}/note")
    @PreAuthorize(DOCTOR)
    public ResponseEntity<CommonResponse<NoteResponse>> saveDraft(@PathVariable UUID encounterId, @Valid @RequestBody NoteRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Draft saved", noteService.saveDraft(encounterId, request));
    }

    @GetMapping("/encounters/{encounterId}/note")
    @PreAuthorize(CLINICAL)
    public ResponseEntity<CommonResponse<NoteResponse>> get(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", noteService.get(encounterId));
    }

    @PostMapping("/encounters/{encounterId}/note/sign")
    @PreAuthorize(DOCTOR)
    public ResponseEntity<CommonResponse<NoteResponse>> sign(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "Note signed", noteService.sign(encounterId));
    }

    @PostMapping("/encounters/{encounterId}/note/addenda")
    @PreAuthorize(DOCTOR)
    public ResponseEntity<CommonResponse<Addendum>> addAddendum(@PathVariable UUID encounterId, @Valid @RequestBody AddendumRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Addendum added", noteService.addAddendum(encounterId, request.text()));
    }

    @GetMapping("/patients/{patientId}/notes")
    @PreAuthorize(DOCTOR)
    public ResponseEntity<CommonResponse<List<NoteResponse>>> patientHistory(@PathVariable UUID patientId) {
        return CommonResponse.of(HttpStatus.OK, "OK", noteService.patientHistory(patientId));
    }
}
