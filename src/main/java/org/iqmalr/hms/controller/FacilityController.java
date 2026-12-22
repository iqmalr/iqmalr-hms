package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.Facility;
import org.iqmalr.hms.repository.FacilityRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.service.CryptoService;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Facilities")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/facilities")
@PreAuthorize("hasRole('ADMIN')")
public class FacilityController {
    private final FacilityRepository facilities;
    private final CryptoService crypto;

    public record FacilityRequest(@NotBlank @Size(max = 150) String name,
                                  @Size(max = 500) String address,
                                  @Size(max = 100) String satusehatOrganizationId,
                                  @Size(max = 200) String satusehatClientId,
                                  String satusehatClientSecret) {
    }

    @GetMapping
    public ResponseEntity<CommonResponse<List<Facility>>> list() {
        return CommonResponse.of(HttpStatus.OK, "OK", facilities.findAll());
    }

    @PostMapping
    public ResponseEntity<CommonResponse<Facility>> create(@Valid @RequestBody FacilityRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Facility created", facilities.save(apply(new Facility(), request)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CommonResponse<Facility>> update(@PathVariable UUID id, @Valid @RequestBody FacilityRequest request) {
        Facility facility = facilities.findById(id).orElseThrow(() -> ApiException.notFound("Facility"));
        return CommonResponse.of(HttpStatus.OK, "Facility updated", facilities.save(apply(facility, request)));
    }

    private Facility apply(Facility facility, FacilityRequest request) {
        facility.setName(request.name());
        facility.setAddress(request.address());
        facility.setSatusehatOrganizationId(request.satusehatOrganizationId());
        facility.setSatusehatClientId(request.satusehatClientId());
        if (StringUtils.hasText(request.satusehatClientSecret())) {
            facility.setSatusehatClientSecretEncrypted(crypto.encrypt(request.satusehatClientSecret()));
        }
        return facility;
    }
}
