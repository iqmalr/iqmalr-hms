package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.iqmalr.hms.service.MedicalServiceService;
import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.MedicalService;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.ServiceRequest;
import org.iqmalr.hms.repository.MedicalServiceRepository;

@Service
@RequiredArgsConstructor
public class MedicalServiceServiceImpl implements MedicalServiceService {
    private final MedicalServiceRepository medicalServices;

    @Override
    public List<MedicalService> list() {
        return medicalServices.findAll();
    }

    @Override
    public MedicalService create(ServiceRequest request) {
        return medicalServices.save(apply(new MedicalService(), request));
    }

    @Override
    public MedicalService update(UUID id, ServiceRequest request) {
        return medicalServices.save(apply(find(id), request));
    }

    @Override
    public void delete(UUID id) {
        medicalServices.delete(find(id));
    }

    private MedicalService find(UUID id) {
        return medicalServices.findById(id).orElseThrow(() -> ApiException.notFound("Service"));
    }

    private static MedicalService apply(MedicalService service, ServiceRequest request) {
        service.setName(request.name());
        service.setCategory(request.category());
        service.setPrice(request.price());
        service.setIcd9Code(request.icd9Code());
        service.setLoincCode(request.loincCode());
        return service;
    }
}
