package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Bed;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

import java.util.UUID;

public interface BedRepository extends JpaRepository<Bed, UUID> {
    boolean existsByRoomId(UUID roomId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Bed b where b.id = :id")
    Optional<Bed> lockById(UUID id);
}
