package org.iqmalr.hms.repository;

import org.iqmalr.hms.model.response.BedOccupancy;
import org.springframework.data.jpa.repository.Query;
import org.iqmalr.hms.entity.Ward;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WardRepository extends JpaRepository<Ward, UUID> {
    @Query("""
            select new org.iqmalr.hms.model.response.BedOccupancy(w.id, w.name, count(b.id), count(a.id))
            from Ward w
            left join Room r on r.wardId = w.id
            left join Bed b on b.roomId = r.id
            left join BedAssignment a on a.bedId = b.id and a.releasedAt is null
            group by w.id, w.name
            order by w.name""")
    List<BedOccupancy> occupancy();
}
