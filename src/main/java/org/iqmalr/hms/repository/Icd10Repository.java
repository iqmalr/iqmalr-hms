package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Icd10;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;

public interface Icd10Repository extends Repository<Icd10, String> {
    @Query("""
            select i from Icd10 i
            where upper(i.code) like upper(concat(:text, '%')) or lower(i.description) like lower(concat('%', :text, '%'))
            order by i.code""")
    Page<Icd10> search(String text, Pageable pageable);

    List<Icd10> findByCodeIn(Collection<String> codes);
}
