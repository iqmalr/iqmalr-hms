package org.iqmalr.hms.service;

public interface TokenBlacklistService {
    void blackListToken(String token, long expirationTimeMillis);

    boolean isTokenBlacklisted(String token);
}
