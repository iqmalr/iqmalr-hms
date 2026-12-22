package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.MedicalService;
import org.iqmalr.hms.repository.MedicalServiceRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Services")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/services")
public class MedicalServiceController {
    private final MedicalServiceRepository services;

    public record ServiceRequest(@NotBlank @Size(max = 150) String name,
                                 @NotNull MedicalService.Category category,
                                 @PositiveOrZero long price) {
    }

    @GetMapping
    public ResponseEntity<CommonResponse<List<MedicalService>>> list() {
        return CommonResponse.of(HttpStatus.OK, "OK", services.findAll());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<MedicalService>> create(@Valid @RequestBody ServiceRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Service created", services.save(apply(new MedicalService(), request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<MedicalService>> update(@PathVariable UUID id, @Valid @RequestBody ServiceRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Service updated", services.save(apply(find(id), request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        services.delete(find(id));
        return CommonResponse.of(HttpStatus.OK, "Service deleted", null);
    }

    private MedicalService find(UUID id) {
        return services.findById(id).orElseThrow(() -> ApiException.notFound("Service"));
    }

    private static MedicalService apply(MedicalService service, ServiceRequest request) {
        service.setName(request.name());
        service.setCategory(request.category());
        service.setPrice(request.price());
        return service;
    }
}
