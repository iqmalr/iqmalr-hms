package org.iqmalr.hms.model.response;

import org.iqmalr.hms.constant.PayerType;
import org.iqmalr.hms.constant.Sex;
import org.iqmalr.hms.entity.PatientAllergy;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PatientResponse(UUID id, String mrn, String nik, String fullName, LocalDate birthDate, Sex sex,
                              String address, String phone, PayerType payerType, String bpjsNumber,
                              String ihsNumber, boolean unidentified, List<PatientAllergy> allergies) {
}
