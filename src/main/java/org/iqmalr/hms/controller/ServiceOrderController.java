package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.ServiceOrder;
import org.iqmalr.hms.model.request.CancelRequest;
import org.iqmalr.hms.model.request.OrderRequest;
import org.iqmalr.hms.model.request.PerformRequest;
import org.iqmalr.hms.model.request.ResultRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.service.ServiceOrderService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Service orders")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class ServiceOrderController {
    private static final String DIAGNOSTIC = "hasAnyRole('NURSE', 'DOCTOR', 'LAB', 'RADIOLOGY')";
    private static final String DOCTOR = "hasRole('DOCTOR')";

    private final ServiceOrderService serviceOrders;

    @PostMapping("/encounters/{encounterId}/orders")
    @PreAuthorize(DOCTOR)
    public ResponseEntity<CommonResponse<ServiceOrder>> order(@PathVariable UUID encounterId, @Valid @RequestBody OrderRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Service ordered", serviceOrders.order(encounterId, request.serviceId()));
    }

    @GetMapping("/encounters/{encounterId}/orders")
    @PreAuthorize(DIAGNOSTIC)
    public ResponseEntity<CommonResponse<List<ServiceOrder>>> list(@PathVariable UUID encounterId) {
        return CommonResponse.of(HttpStatus.OK, "OK", serviceOrders.list(encounterId));
    }

    @PostMapping("/orders/{id}/perform")
    @PreAuthorize(DIAGNOSTIC)
    public ResponseEntity<CommonResponse<ServiceOrder>> perform(@PathVariable UUID id, @Valid @RequestBody(required = false) PerformRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Service performed", serviceOrders.perform(id,
                request == null ? null : request.specimen(), request == null ? null : request.specimenCode()));
    }

    @PostMapping("/orders/{id}/result")
    @PreAuthorize(DIAGNOSTIC)
    public ResponseEntity<CommonResponse<ServiceOrder>> recordResult(@PathVariable UUID id, @Valid @RequestBody ResultRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Result recorded", serviceOrders.recordResult(id, request.result(), request.impression()));
    }

    @PostMapping("/orders/{id}/validate")
    @PreAuthorize(DOCTOR)
    public ResponseEntity<CommonResponse<ServiceOrder>> validate(@PathVariable UUID id) {
        return CommonResponse.of(HttpStatus.OK, "Result validated", serviceOrders.validate(id));
    }

    @GetMapping("/lab-orders")
    @PreAuthorize("hasRole('LAB')")
    public ResponseEntity<CommonResponse<List<ServiceOrder>>> laboratoryWorklist() {
        return CommonResponse.of(HttpStatus.OK, "OK", serviceOrders.laboratoryWorklist());
    }

    @GetMapping("/radiology-orders")
    @PreAuthorize("hasAnyRole('RADIOLOGY', 'DOCTOR')")
    public ResponseEntity<CommonResponse<List<ServiceOrder>>> radiologyWorklist() {
        return CommonResponse.of(HttpStatus.OK, "OK", serviceOrders.radiologyWorklist());
    }

    @PostMapping("/orders/{id}/cancel")
    @PreAuthorize(DOCTOR)
    public ResponseEntity<CommonResponse<ServiceOrder>> cancel(@PathVariable UUID id, @Valid @RequestBody CancelRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Service order cancelled", serviceOrders.cancel(id, request.reason()));
    }
}
