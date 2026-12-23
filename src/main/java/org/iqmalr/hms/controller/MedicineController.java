package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.MedicineService;
import org.iqmalr.hms.entity.Medicine;
import org.iqmalr.hms.entity.MedicinePrice;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.request.MedicineRequest;
import org.iqmalr.hms.model.request.PriceRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Medicines")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/medicines")
public class MedicineController {
    private static final String CAN_MANAGE = "hasAnyRole('ADMIN', 'PHARMACIST')";

    private final MedicineService medicines;

    @GetMapping
    public ResponseEntity<CommonResponse<Page<Medicine>>> search(@RequestParam(defaultValue = "") String name, Pageable pageable) {
        return CommonResponse.of(HttpStatus.OK, "OK", medicines.search(name, pageable));
    }

    @GetMapping("/prices")
    public ResponseEntity<CommonResponse<List<MedicinePrice>>> prices() {
        return CommonResponse.of(HttpStatus.OK, "OK", medicines.prices());
    }

    @PostMapping
    @PreAuthorize(CAN_MANAGE)
    public ResponseEntity<CommonResponse<Medicine>> create(@Valid @RequestBody MedicineRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Medicine created", medicines.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize(CAN_MANAGE)
    public ResponseEntity<CommonResponse<Medicine>> update(@PathVariable UUID id, @Valid @RequestBody MedicineRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Medicine updated", medicines.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(CAN_MANAGE)
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        medicines.delete(id);
        return CommonResponse.of(HttpStatus.OK, "Medicine deleted", null);
    }

    @PutMapping("/{id}/price")
    @PreAuthorize(CAN_MANAGE)
    public ResponseEntity<CommonResponse<MedicinePrice>> setPrice(@PathVariable UUID id, @Valid @RequestBody PriceRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Price set", medicines.setPrice(id, request));
    }
}
