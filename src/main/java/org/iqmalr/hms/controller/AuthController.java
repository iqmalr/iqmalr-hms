package org.iqmalr.hms.controller;

import org.iqmalr.hms.constant.ApiBash;
import org.iqmalr.hms.constant.Constant;
import org.iqmalr.hms.model.request.AuthRequest;
import org.iqmalr.hms.model.response.AuthResponse;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.model.response.LogoutResponse;
import org.iqmalr.hms.service.AuthService;
import org.iqmalr.hms.service.LoginRateLimiter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Auth")
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiBash.AUTH)
public class AuthController {
    private final AuthService authService;
    private final LoginRateLimiter loginRateLimiter;

    @PostMapping(ApiBash.LOGIN)
    public ResponseEntity<CommonResponse<AuthResponse>> login(@Valid @RequestBody AuthRequest authRequest, HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        loginRateLimiter.checkAllowed(ip);
        try {
            AuthResponse response = authService.login(authRequest);
            return CommonResponse.of(HttpStatus.OK,
                    response.getAccessToken() == null ? Constant.FACILITY_CHOICE_REQUIRED : ApiBash.SUCCESS_LOGIN, response);
        } catch (BadCredentialsException e) {
            loginRateLimiter.recordFailure(ip);
            throw e;
        }
    }

    @PostMapping(ApiBash.SWITCH_FACILITY)
    public ResponseEntity<CommonResponse<AuthResponse>> switchFacility(@Valid @RequestBody SwitchFacilityRequest request) {
        return CommonResponse.of(HttpStatus.OK, ApiBash.SUCCESS_LOGIN, authService.switchFacility(request.facilityId()));
    }

    public record SwitchFacilityRequest(@NotNull UUID facilityId) {
    }

    @PostMapping(ApiBash.LOGOUT)
    public ResponseEntity<CommonResponse<LogoutResponse>> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        return CommonResponse.of(HttpStatus.OK, ApiBash.SUCCESS_LOGOUT, authService.logout(authorizationHeader));
    }
}
