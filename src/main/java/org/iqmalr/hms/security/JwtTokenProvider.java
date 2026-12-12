package org.iqmalr.hms.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import jakarta.annotation.PostConstruct;
import org.iqmalr.hms.common.CurrentUser;
import org.iqmalr.hms.common.Role;
import org.iqmalr.hms.constant.Constant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class JwtTokenProvider {
    private static final String CLAIM_USER_ID = "uid";
    private static final String CLAIM_FACILITY_ID = "fid";
    private static final String CLAIM_ROLES = "roles";

    @Value("${iqmalrhms.secret-key}")
    private String secretKey;
    @Value("${iqmalrhms.expiration}")
    private long expirationTime;

    @PostConstruct
    void validateSecret() {
        if (secretKey == null || secretKey.length() < 32) {
            throw new IllegalStateException(Constant.SECRET_TOO_SHORT);
        }
    }

    public String resolveToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith(Constant.BEARER_PREFIX)) {
            return null;
        }
        return authorizationHeader.substring(Constant.BEARER_PREFIX.length());
    }

    public CurrentUser parse(String token) {
        try {
            DecodedJWT jwt = getDecodedJWT(token);
            String userId = jwt.getClaim(CLAIM_USER_ID).asString();
            if (userId == null || jwt.getExpiresAt().before(new Date())) {
                return null;
            }
            String facilityId = jwt.getClaim(CLAIM_FACILITY_ID).asString();
            List<Role> roles = jwt.getClaim(CLAIM_ROLES).asList(Role.class);
            Set<Role> roleSet = EnumSet.noneOf(Role.class);
            if (roles != null) {
                roleSet.addAll(roles);
            }
            return new CurrentUser(UUID.fromString(userId), jwt.getSubject(),
                    facilityId == null ? null : UUID.fromString(facilityId), roleSet);
        } catch (Exception e) {
            return null;
        }
    }

    public boolean validateToken(String token) {
        try {
            return !getDecodedJWT(token).getExpiresAt().before(new Date());
        } catch (Exception e) {
            return false;
        }
    }

    public String generateToken(CurrentUser user) {
        return JWT.create()
                .withSubject(user.username())
                .withClaim(CLAIM_USER_ID, user.id().toString())
                .withClaim(CLAIM_FACILITY_ID, user.facilityId() == null ? null : user.facilityId().toString())
                .withClaim(CLAIM_ROLES, user.roles().stream().map(Role::name).toList())
                // unique id: two logins in the same second must not yield the same (blacklistable) token
                .withJWTId(UUID.randomUUID().toString())
                .withExpiresAt(new Date(System.currentTimeMillis() + expirationTime))
                .sign(Algorithm.HMAC512(secretKey));
    }

    public long getExpirationTime(String token) {
        return getDecodedJWT(token).getExpiresAt().getTime() - System.currentTimeMillis();
    }

    private DecodedJWT getDecodedJWT(String token) {
        return JWT.require(Algorithm.HMAC512(secretKey))
                .build()
                .verify(token);
    }
}
