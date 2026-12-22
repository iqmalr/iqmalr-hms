package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.Practitioner;
import org.iqmalr.hms.repository.PractitionerRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Practitioners")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/practitioners")
public class PractitionerController {
    private final PractitionerRepository practitioners;
    private final UserAccountRepository users;

    public record PractitionerRequest(@NotBlank @Size(max = 150) String name,
                                      @NotNull Practitioner.Type type,
                                      UUID userId,
                                      @Size(max = 100) String satusehatPractitionerId) {
    }

    @GetMapping
    public ResponseEntity<CommonResponse<List<Practitioner>>> list() {
        return CommonResponse.of(HttpStatus.OK, "OK", practitioners.findAll());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Practitioner>> create(@Valid @RequestBody PractitionerRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Practitioner created", practitioners.save(apply(new Practitioner(), request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Practitioner>> update(@PathVariable UUID id, @Valid @RequestBody PractitionerRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Practitioner updated", practitioners.save(apply(find(id), request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        practitioners.delete(find(id));
        return CommonResponse.of(HttpStatus.OK, "Practitioner deleted", null);
    }

    private Practitioner find(UUID id) {
        return practitioners.findById(id).orElseThrow(() -> ApiException.notFound("Practitioner"));
    }

    private Practitioner apply(Practitioner practitioner, PractitionerRequest request) {
        if (request.userId() != null && !users.existsById(request.userId())) {
            throw ApiException.badRequest("Unknown user id");
        }
        practitioner.setName(request.name());
        practitioner.setType(request.type());
        practitioner.setUserId(request.userId());
        practitioner.setSatusehatPractitionerId(request.satusehatPractitionerId());
        return practitioner;
    }
}
