package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.Referral;
import org.iqmalr.hms.model.request.ReferralRequest;

import java.util.List;
import java.util.UUID;

public interface ReferralService {
    Referral record(UUID encounterId, ReferralRequest request);

    List<Referral> history(UUID encounterId);
}
