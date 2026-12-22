package org.iqmalr.hms.controller;

import org.iqmalr.hms.repository.FacilityRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.entity.UserAccount;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.repository.UserAccountRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Tag(name = "Users")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {
    private final UserAccountRepository users;
    private final FacilityRepository facilities;
    private final PasswordEncoder passwordEncoder;

    public record CreateUserRequest(@NotBlank @Size(max = 50) String username,
                                    @NotBlank @Size(min = 8, max = 72) String password,
                                    @NotEmpty Set<Role> roles,
                                    Set<UUID> facilityIds) {
    }

    public record RolesRequest(@NotEmpty Set<Role> roles) {
    }

    public record FacilitiesRequest(@NotNull Set<UUID> facilityIds) {
    }

    public record UserResponse(UUID id, String username, Set<Role> roles, Set<UUID> facilityIds) {
        static UserResponse of(UserAccount user) {
            return new UserResponse(user.getId(), user.getUsername(), user.getRoles(), user.getFacilityIds());
        }
    }

    @GetMapping
    public ResponseEntity<CommonResponse<Page<UserResponse>>> list(Pageable pageable) {
        return CommonResponse.of(HttpStatus.OK, "OK", users.findAll(pageable).map(UserResponse::of));
    }

    @PostMapping
    public ResponseEntity<CommonResponse<UserResponse>> create(@Valid @RequestBody CreateUserRequest request) {
        if (users.findByUsername(request.username()).isPresent()) {
            throw ApiException.conflict("Username is already taken");
        }
        Set<UUID> facilityIds = request.facilityIds() == null ? Set.of() : request.facilityIds();
        requireFacilitiesExist(facilityIds);
        UserAccount user = users.save(UserAccount.builder()
                .username(request.username())
                .password(passwordEncoder.encode(request.password()))
                .roles(new HashSet<>(request.roles()))
                .facilityIds(new HashSet<>(facilityIds))
                .build());
        return CommonResponse.of(HttpStatus.CREATED, "User created", UserResponse.of(user));
    }

    @PutMapping("/{id}/roles")
    public ResponseEntity<CommonResponse<UserResponse>> assignRoles(@PathVariable UUID id, @Valid @RequestBody RolesRequest request) {
        UserAccount user = find(id);
        user.setRoles(new HashSet<>(request.roles()));
        return CommonResponse.of(HttpStatus.OK, "Roles updated", UserResponse.of(users.save(user)));
    }

    @PutMapping("/{id}/facilities")
    public ResponseEntity<CommonResponse<UserResponse>> assignFacilities(@PathVariable UUID id, @Valid @RequestBody FacilitiesRequest request) {
        requireFacilitiesExist(request.facilityIds());
        UserAccount user = find(id);
        user.setFacilityIds(new HashSet<>(request.facilityIds()));
        return CommonResponse.of(HttpStatus.OK, "Facilities updated", UserResponse.of(users.save(user)));
    }

    private UserAccount find(UUID id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
    }

    private void requireFacilitiesExist(Set<UUID> facilityIds) {
        if (facilities.findAllById(facilityIds).size() != facilityIds.size()) {
            throw ApiException.badRequest("Unknown facility id");
        }
    }
}
