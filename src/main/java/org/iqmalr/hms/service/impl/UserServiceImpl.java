package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.iqmalr.hms.service.UserService;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.iqmalr.hms.entity.UserAccount;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.CreateUserRequest;
import org.iqmalr.hms.model.request.FacilitiesRequest;
import org.iqmalr.hms.model.request.RolesRequest;
import org.iqmalr.hms.model.response.UserResponse;
import org.iqmalr.hms.repository.FacilityRepository;
import org.iqmalr.hms.repository.UserAccountRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
    private final UserAccountRepository users;
    private final FacilityRepository facilities;
    private final PasswordEncoder passwordEncoder;

    @Override
    public Page<UserResponse> list(Pageable pageable) {
        return users.findAll(pageable).map(UserResponse::of);
    }

    @Override
    public UserResponse create(CreateUserRequest request) {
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
        return UserResponse.of(user);
    }

    @Override
    public UserResponse assignRoles(UUID id, RolesRequest request) {
        UserAccount user = find(id);
        user.setRoles(new HashSet<>(request.roles()));
        return UserResponse.of(users.save(user));
    }

    @Override
    public UserResponse assignFacilities(UUID id, FacilitiesRequest request) {
        requireFacilitiesExist(request.facilityIds());
        UserAccount user = find(id);
        user.setFacilityIds(new HashSet<>(request.facilityIds()));
        return UserResponse.of(users.save(user));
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
