package org.iqmalr.hms.integration;

import lombok.Getter;

@Getter
public class SatusehatException extends RuntimeException {
    private final boolean retryable;

    public SatusehatException(boolean retryable, String message) {
        super(message);
        this.retryable = retryable;
    }

    public static SatusehatException permanent(String message) {
        return new SatusehatException(false, message);
    }

    public static SatusehatException temporary(String message) {
        return new SatusehatException(true, message);
    }
}
