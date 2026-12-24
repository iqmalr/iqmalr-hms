package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Room;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RoomRepository extends JpaRepository<Room, UUID> {
    boolean existsByWardId(UUID wardId);
}
