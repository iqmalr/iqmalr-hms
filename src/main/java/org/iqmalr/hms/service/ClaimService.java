package org.iqmalr.hms.service;

import org.iqmalr.hms.model.response.ClaimData;

import java.util.UUID;

public interface ClaimService {
    ClaimData claimData(UUID encounterId);
}
