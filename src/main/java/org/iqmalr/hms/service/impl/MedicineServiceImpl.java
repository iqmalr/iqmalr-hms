package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.iqmalr.hms.service.MedicineService;
import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.Medicine;
import org.iqmalr.hms.entity.MedicinePrice;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.MedicineRequest;
import org.iqmalr.hms.model.request.PriceRequest;
import org.iqmalr.hms.repository.MedicinePriceRepository;
import org.iqmalr.hms.repository.MedicineRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MedicineServiceImpl implements MedicineService {
    private final MedicineRepository medicines;
    private final MedicinePriceRepository prices;

    @Override
    public Page<Medicine> search(String name, Pageable pageable) {
        return medicines.findByNameContainingIgnoreCase(name.trim(), pageable);
    }

    @Override
    public List<MedicinePrice> prices() {
        return prices.findAll();
    }

    @Override
    public Medicine create(MedicineRequest request) {
        return medicines.save(apply(new Medicine(), request));
    }

    @Override
    public Medicine update(UUID id, MedicineRequest request) {
        return medicines.save(apply(find(id), request));
    }

    @Override
    public void delete(UUID id) {
        medicines.delete(find(id));
    }

    @Override
    @Transactional
    public MedicinePrice setPrice(UUID id, PriceRequest request) {
        MedicinePrice price = prices.findByMedicineId(find(id).getId()).orElseGet(() -> {
            MedicinePrice created = new MedicinePrice();
            created.setMedicineId(id);
            return created;
        });
        price.setPrice(request.price());
        return prices.save(price);
    }

    private Medicine find(UUID id) {
        return medicines.findById(id).orElseThrow(() -> ApiException.notFound("Medicine"));
    }

    private static Medicine apply(Medicine medicine, MedicineRequest request) {
        medicine.setName(request.name().trim());
        medicine.setUnit(request.unit().trim());
        medicine.setKfaCode(request.kfaCode());
        return medicine;
    }
}
