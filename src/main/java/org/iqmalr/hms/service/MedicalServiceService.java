package org.iqmalr.hms.service;

import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.MedicalService;
import org.iqmalr.hms.model.request.ServiceRequest;

public interface MedicalServiceService {
    List<MedicalService> list();

    MedicalService create(ServiceRequest request);

    MedicalService update(UUID id, ServiceRequest request);

    void delete(UUID id);
}
