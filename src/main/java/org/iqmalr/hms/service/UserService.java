package org.iqmalr.hms.service;

import java.util.UUID;
import org.iqmalr.hms.model.request.CreateUserRequest;
import org.iqmalr.hms.model.request.FacilitiesRequest;
import org.iqmalr.hms.model.request.RolesRequest;
import org.iqmalr.hms.model.response.UserResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface UserService {
    Page<UserResponse> list(Pageable pageable);

    UserResponse create(CreateUserRequest request);

    UserResponse assignRoles(UUID id, RolesRequest request);

    UserResponse assignFacilities(UUID id, FacilitiesRequest request);
}
