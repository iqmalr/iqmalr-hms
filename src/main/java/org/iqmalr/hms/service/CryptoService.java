package org.iqmalr.hms.service;

public interface CryptoService {
    String encrypt(String plain);

    String decrypt(String stored);

    String hash(String value);
}
