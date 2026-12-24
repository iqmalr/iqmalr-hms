package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Bed;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface BedRepository extends JpaRepository<Bed, UUID> {
    boolean existsByRoomId(UUID roomId);
}
