package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Ward;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface WardRepository extends JpaRepository<Ward, UUID> {
}
