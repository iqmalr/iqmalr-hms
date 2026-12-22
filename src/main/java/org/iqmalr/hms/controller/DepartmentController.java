package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.Department;
import org.iqmalr.hms.repository.DepartmentRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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

@Tag(name = "Departments")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/departments")
public class DepartmentController {
    private final DepartmentRepository departments;

    public record DepartmentRequest(@NotBlank @Size(max = 100) String name, @Size(max = 100) String satusehatLocationId) {
    }

    @GetMapping
    public ResponseEntity<CommonResponse<List<Department>>> list() {
        return CommonResponse.of(HttpStatus.OK, "OK", departments.findAll());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Department>> create(@Valid @RequestBody DepartmentRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Department created", departments.save(apply(new Department(), request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Department>> update(@PathVariable UUID id, @Valid @RequestBody DepartmentRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Department updated", departments.save(apply(find(id), request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        departments.delete(find(id));
        return CommonResponse.of(HttpStatus.OK, "Department deleted", null);
    }

    private Department find(UUID id) {
        return departments.findById(id).orElseThrow(() -> ApiException.notFound("Department"));
    }

    private static Department apply(Department department, DepartmentRequest request) {
        department.setName(request.name());
        department.setSatusehatLocationId(request.satusehatLocationId());
        return department;
    }
}
