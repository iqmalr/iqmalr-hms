package org.iqmalr.hms.model.request;

import org.iqmalr.hms.entity.Patient;
import org.iqmalr.hms.entity.PatientAllergy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class PatientDto {
    private PatientDto() {
    }

    public record PatientRequest(@Pattern(regexp = "\\d{16}", message = "must be 16 digits") String nik,
                                 @NotBlank @Size(max = 150) String fullName,
                                 @NotNull @PastOrPresent LocalDate birthDate,
                                 @NotNull Patient.Sex sex,
                                 @Size(max = 500) String address,
                                 @Size(max = 30) String phone,
                                 @NotNull Patient.PayerType payerType,
                                 @Size(max = 20) String bpjsNumber,
                                 Boolean confirmNewPerson) {
        public boolean confirmsNewPerson() {
            return Boolean.TRUE.equals(confirmNewPerson);
        }
    }

    public record AllergyRequest(UUID medicineId, @Size(max = 200) String substanceText, @Size(max = 500) String note) {
    }

    public record PatientResponse(UUID id, String mrn, String nik, String fullName, LocalDate birthDate, Patient.Sex sex,
                                  String address, String phone, Patient.PayerType payerType, String bpjsNumber,
                                  String ihsNumber, List<PatientAllergy> allergies) {
    }
}
