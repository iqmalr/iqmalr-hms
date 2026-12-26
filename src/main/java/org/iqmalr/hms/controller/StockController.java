package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.Depot;
import org.iqmalr.hms.entity.StockBatch;
import org.iqmalr.hms.entity.StockMovement;
import org.iqmalr.hms.service.StockService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.request.AdjustRequest;
import org.iqmalr.hms.model.request.ReceiveRequest;
import org.iqmalr.hms.model.request.DepotRequest;
import org.iqmalr.hms.model.request.TransferStockRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Stock")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/stock")
public class StockController {
    private static final String PHARMACIST = "hasRole('PHARMACIST')";
    private static final String CAN_VIEW = "hasAnyRole('ADMIN', 'PHARMACIST')";

    private final StockService stockService;

    @GetMapping("/batches")
    @PreAuthorize(CAN_VIEW)
    public ResponseEntity<CommonResponse<List<StockBatch>>> list(@RequestParam(required = false) UUID medicineId) {
        return CommonResponse.of(HttpStatus.OK, "OK", stockService.list(medicineId));
    }

    @GetMapping("/batches/{batchId}/movements")
    @PreAuthorize(CAN_VIEW)
    public ResponseEntity<CommonResponse<List<StockMovement>>> movements(@PathVariable UUID batchId) {
        return CommonResponse.of(HttpStatus.OK, "OK", stockService.movements(batchId));
    }

    @PostMapping("/receive")
    @PreAuthorize(PHARMACIST)
    public ResponseEntity<CommonResponse<StockBatch>> receive(@Valid @RequestBody ReceiveRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Stock received", stockService.receive(request));
    }

    @GetMapping("/depots")
    @PreAuthorize("hasAnyRole('ADMIN', 'PHARMACIST', 'NURSE', 'DOCTOR')")
    public ResponseEntity<CommonResponse<List<Depot>>> depots() {
        return CommonResponse.of(HttpStatus.OK, "OK", stockService.depots());
    }

    @PostMapping("/depots")
    @PreAuthorize(CAN_VIEW)
    public ResponseEntity<CommonResponse<Depot>> createDepot(@Valid @RequestBody DepotRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Depot created", stockService.createDepot(request.name()));
    }

    @PostMapping("/batches/{batchId}/transfer")
    @PreAuthorize(PHARMACIST)
    public ResponseEntity<CommonResponse<StockBatch>> transfer(@PathVariable UUID batchId, @Valid @RequestBody TransferStockRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Stock transferred", stockService.transfer(batchId, request));
    }

    @PostMapping("/batches/{batchId}/adjust")
    @PreAuthorize(PHARMACIST)
    public ResponseEntity<CommonResponse<StockBatch>> adjust(@PathVariable UUID batchId, @Valid @RequestBody AdjustRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Stock adjusted", stockService.adjust(batchId, request));
    }
}
