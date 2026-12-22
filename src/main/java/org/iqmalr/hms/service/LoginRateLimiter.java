package org.iqmalr.hms.service;

public interface LoginRateLimiter {
    void checkAllowed(String ip);

    void recordFailure(String ip);
}
