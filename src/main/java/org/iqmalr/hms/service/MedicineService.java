package org.iqmalr.hms.service;

import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.Medicine;
import org.iqmalr.hms.entity.MedicinePrice;
import org.iqmalr.hms.model.request.MedicineRequest;
import org.iqmalr.hms.model.request.PriceRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface MedicineService {
    Page<Medicine> search(String name, Pageable pageable);

    List<MedicinePrice> prices();

    Medicine create(MedicineRequest request);

    Medicine update(UUID id, MedicineRequest request);

    void delete(UUID id);

    MedicinePrice setPrice(UUID id, PriceRequest request);
}
