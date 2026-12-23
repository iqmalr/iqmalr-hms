package org.iqmalr.hms.service.impl;

import org.iqmalr.hms.model.response.FacilityOption;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.security.CurrentUser;
import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.constant.Constant;
import org.iqmalr.hms.entity.UserAccount;
import org.iqmalr.hms.repository.FacilityRepository;
import org.iqmalr.hms.model.request.AuthRequest;
import org.iqmalr.hms.model.response.AuthResponse;
import org.iqmalr.hms.model.response.LogoutResponse;
import org.iqmalr.hms.repository.UserAccountRepository;
import org.iqmalr.hms.security.JwtTokenProvider;
import org.iqmalr.hms.service.AuthService;
import org.iqmalr.hms.service.TokenBlacklistService;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenBlacklistService tokenBlacklistService;
    private final AuthenticationManager authenticationManager;
    private final UserAccountRepository userAccountRepository;
    private final FacilityRepository facilityRepository;

    @Override
    public AuthResponse login(AuthRequest authRequest) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(authRequest.getUsername(), authRequest.getPassword())
        );
        return issue((UserAccount) authentication.getPrincipal(), authRequest.getFacilityId());
    }

    @Override
    public AuthResponse switchFacility(UUID facilityId) {
        UserAccount user = userAccountRepository.findById(Current.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, Constant.TOKEN_INVALID));
        return issue(user, facilityId);
    }

    @Override
    public LogoutResponse logout(String authorizationHeader) {
        String token = jwtTokenProvider.resolveToken(authorizationHeader);
        if (token == null || !jwtTokenProvider.validateToken(token)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, Constant.TOKEN_INVALID);
        }
        long expirationTime = jwtTokenProvider.getExpirationTime(token);
        tokenBlacklistService.blackListToken(token, expirationTime);
        return LogoutResponse.builder()
                .message(Constant.LOGOUT_SUCCESS_MESSAGE)
                .expiredIn(expirationTime)
                .build();
    }

    private AuthResponse issue(UserAccount user, UUID requestedFacilityId) {
        Set<UUID> assigned = user.getFacilityIds();
        UUID facilityId = requestedFacilityId;
        if (facilityId == null && assigned.size() == 1) {
            facilityId = assigned.iterator().next();
        }
        if (facilityId == null && assigned.size() > 1) {
            return AuthResponse.builder()
                    .facilities(facilityRepository.findAllById(assigned).stream()
                            .map(facility -> new FacilityOption(facility.getId(), facility.getName()))
                            .toList())
                    .build();
        }
        if (facilityId != null && !assigned.contains(facilityId)
                && !(user.getRoles().contains(Role.ADMIN) && facilityRepository.existsById(facilityId))) {
            throw ApiException.forbidden(Constant.FACILITY_NOT_ALLOWED);
        }
        CurrentUser current = new CurrentUser(user.getId(), user.getUsername(), facilityId, user.getRoles());
        return AuthResponse.builder()
                .accessToken(jwtTokenProvider.generateToken(current))
                .facilityId(facilityId)
                .build();
    }
}
