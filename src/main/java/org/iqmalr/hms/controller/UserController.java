package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.UserService;
import org.iqmalr.hms.model.request.CreateUserRequest;
import org.iqmalr.hms.model.request.FacilitiesRequest;
import org.iqmalr.hms.model.request.RolesRequest;
import org.iqmalr.hms.model.response.UserResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Users")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {
    private final UserService users;

    @GetMapping
    public ResponseEntity<CommonResponse<Page<UserResponse>>> list(Pageable pageable) {
        return CommonResponse.of(HttpStatus.OK, "OK", users.list(pageable));
    }

    @PostMapping
    public ResponseEntity<CommonResponse<UserResponse>> create(@Valid @RequestBody CreateUserRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "User created", users.create(request));
    }

    @PutMapping("/{id}/roles")
    public ResponseEntity<CommonResponse<UserResponse>> assignRoles(@PathVariable UUID id, @Valid @RequestBody RolesRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Roles updated", users.assignRoles(id, request));
    }

    @PutMapping("/{id}/facilities")
    public ResponseEntity<CommonResponse<UserResponse>> assignFacilities(@PathVariable UUID id, @Valid @RequestBody FacilitiesRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Facilities updated", users.assignFacilities(id, request));
    }
}
