package org.iqmalr.hms.service;

import org.iqmalr.hms.constant.Sex;
import org.iqmalr.hms.entity.PatientAllergy;
import org.iqmalr.hms.model.request.AllergyRequest;
import org.iqmalr.hms.model.request.PatientRequest;
import org.iqmalr.hms.model.response.PatientResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.time.LocalDate;
import java.util.UUID;

public interface PatientService {
    PatientResponse register(PatientRequest request);

    PatientResponse registerUnidentified(Sex sex, int estimatedAge);

    PatientResponse merge(UUID sourceId, UUID targetId);

    PatientResponse update(UUID id, PatientRequest request);

    PatientResponse get(UUID id);

    Page<PatientResponse> search(String mrn, String nik, String name, LocalDate birthDate, Pageable pageable);

    void delete(UUID id);

    PatientAllergy addAllergy(UUID patientId, AllergyRequest request);

    void removeAllergy(UUID patientId, UUID allergyId);
}
