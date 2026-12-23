package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.DepartmentService;
import org.iqmalr.hms.model.request.DepartmentRequest;
import org.iqmalr.hms.entity.Department;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
    private final DepartmentService departments;

    @GetMapping
    public ResponseEntity<CommonResponse<List<Department>>> list() {
        return CommonResponse.of(HttpStatus.OK, "OK", departments.list());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Department>> create(@Valid @RequestBody DepartmentRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Department created", departments.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Department>> update(@PathVariable UUID id, @Valid @RequestBody DepartmentRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Department updated", departments.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CommonResponse<Void>> delete(@PathVariable UUID id) {
        departments.delete(id);
        return CommonResponse.of(HttpStatus.OK, "Department deleted", null);
    }
}
