package org.iqmalr.hms.service;

import org.iqmalr.hms.model.request.AuthRequest;
import org.iqmalr.hms.model.response.AuthResponse;
import org.iqmalr.hms.model.response.LogoutResponse;

import java.util.UUID;

public interface AuthService {
    AuthResponse login(AuthRequest authRequest);

    AuthResponse switchFacility(UUID facilityId);

    LogoutResponse logout(String authorizationHeader);
}
