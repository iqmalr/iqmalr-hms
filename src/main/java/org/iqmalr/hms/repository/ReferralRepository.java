package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Referral;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReferralRepository extends JpaRepository<Referral, UUID> {
    List<Referral> findByEncounterIdOrderByCreatedAt(UUID encounterId);
}
