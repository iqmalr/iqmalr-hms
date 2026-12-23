package org.iqmalr.hms.model.request;

import org.iqmalr.hms.constant.PayerType;
import org.iqmalr.hms.constant.Sex;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record PatientRequest(@Pattern(regexp = "\\d{16}", message = "must be 16 digits") String nik,
                             @NotBlank @Size(max = 150) String fullName,
                             @NotNull @PastOrPresent LocalDate birthDate,
                             @NotNull Sex sex,
                             @Size(max = 500) String address,
                             @Size(max = 30) String phone,
                             @NotNull PayerType payerType,
                             @Size(max = 20) String bpjsNumber,
                             Boolean confirmNewPerson) {
    public boolean confirmsNewPerson() {
        return Boolean.TRUE.equals(confirmNewPerson);
    }
}
