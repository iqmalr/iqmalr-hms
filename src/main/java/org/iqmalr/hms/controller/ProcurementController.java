package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.Supplier;
import org.iqmalr.hms.model.request.PurchaseOrderRequest;
import org.iqmalr.hms.model.request.ReceiveRequest;
import org.iqmalr.hms.model.request.SupplierRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.response.PurchaseOrderResponse;
import org.iqmalr.hms.service.ProcurementService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Procurement")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class ProcurementController {
    private static final String PHARMACIST = "hasRole('PHARMACIST')";
    private static final String CAN_VIEW = "hasAnyRole('ADMIN', 'PHARMACIST')";

    private final ProcurementService procurement;

    @GetMapping("/suppliers")
    @PreAuthorize(CAN_VIEW)
    public ResponseEntity<CommonResponse<List<Supplier>>> suppliers() {
        return CommonResponse.of(HttpStatus.OK, "OK", procurement.suppliers());
    }

    @PostMapping("/suppliers")
    @PreAuthorize(CAN_VIEW)
    public ResponseEntity<CommonResponse<Supplier>> createSupplier(@Valid @RequestBody SupplierRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Supplier created", procurement.createSupplier(request));
    }

    @GetMapping("/purchase-orders")
    @PreAuthorize(CAN_VIEW)
    public ResponseEntity<CommonResponse<List<PurchaseOrderResponse>>> orders() {
        return CommonResponse.of(HttpStatus.OK, "OK", procurement.orders());
    }

    @PostMapping("/purchase-orders")
    @PreAuthorize(PHARMACIST)
    public ResponseEntity<CommonResponse<PurchaseOrderResponse>> order(@Valid @RequestBody PurchaseOrderRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Purchase order created", procurement.order(request));
    }

    @PostMapping("/purchase-orders/{id}/receipts")
    @PreAuthorize(PHARMACIST)
    public ResponseEntity<CommonResponse<PurchaseOrderResponse>> receive(@PathVariable UUID id, @Valid @RequestBody ReceiveRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Goods received", procurement.receive(id, request));
    }

    @PostMapping("/purchase-orders/{id}/cancel")
    @PreAuthorize(PHARMACIST)
    public ResponseEntity<CommonResponse<PurchaseOrderResponse>> cancel(@PathVariable UUID id) {
        return CommonResponse.of(HttpStatus.OK, "Purchase order cancelled", procurement.cancel(id));
    }
}
