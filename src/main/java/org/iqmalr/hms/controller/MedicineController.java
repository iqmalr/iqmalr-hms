package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.Medicine;
import org.iqmalr.hms.entity.MedicinePrice;
import org.iqmalr.hms.repository.MedicinePriceRepository;
import org.iqmalr.hms.repository.MedicineRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.request.PharmacyDto.MedicineRequest;
import org.iqmalr.hms.model.request.PharmacyDto.PriceRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Medicines")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/medicines")
public class MedicineController {
    private static final String CAN_MANAGE = "hasAnyRole('ADMIN', 'PHARMACIST')";

    private final MedicineRepository medicines;
    private final MedicinePriceRepository prices;

    @GetMapping
    public ResponseEntity<CommonResponse<Page<Medicine>>> search(@RequestParam(defaultValue = "") String name, Pageable pageable) {
        return CommonResponse.of(HttpStatus.OK, "OK", medicines.findByNameContainingIgnoreCase(name.trim(), pageable));
    }

    @GetMapping("/prices")
    public ResponseEntity<CommonResponse<List<MedicinePrice>>> prices() {
        return CommonResponse.of(HttpStatus.OK, "OK", prices.findAll());
    }

    @PostMapping
    @PreAuthorize(CAN_MANAGE)
    public ResponseEntity<CommonResponse<Medicine>> create(@Valid @RequestBody MedicineRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Medicine created", medicines.save(apply(new Medicine(), request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize(CAN_MANAGE)
    public ResponseEntity<CommonResponse<Medicine>> update(@PathVariable UUID id, @Valid @RequestBody MedicineRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Medicine updated", medicines.save(apply(find(id), request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(CAN_MANAGE)
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        medicines.delete(find(id));
        return CommonResponse.of(HttpStatus.OK, "Medicine deleted", null);
    }

    @Transactional
    @PutMapping("/{id}/price")
    @PreAuthorize(CAN_MANAGE)
    public ResponseEntity<CommonResponse<MedicinePrice>> setPrice(@PathVariable UUID id, @Valid @RequestBody PriceRequest request) {
        MedicinePrice price = prices.findByMedicineId(find(id).getId()).orElseGet(() -> {
            MedicinePrice created = new MedicinePrice();
            created.setMedicineId(id);
            return created;
        });
        price.setPrice(request.price());
        return CommonResponse.of(HttpStatus.OK, "Price set", prices.save(price));
    }

    private Medicine find(UUID id) {
        return medicines.findById(id).orElseThrow(() -> ApiException.notFound("Medicine"));
    }

    private static Medicine apply(Medicine medicine, MedicineRequest request) {
        medicine.setName(request.name().trim());
        medicine.setUnit(request.unit().trim());
        medicine.setKfaCode(request.kfaCode());
        return medicine;
    }
}
