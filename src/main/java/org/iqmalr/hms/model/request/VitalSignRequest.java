package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;

public record VitalSignRequest(@Min(30) @Max(300) Integer systolic,
                               @Min(20) @Max(200) Integer diastolic,
                               @Min(20) @Max(300) Integer heartRate,
                               @Min(4) @Max(80) Integer respiratoryRate,
                               @DecimalMin("25.0") @DecimalMax("45.0") BigDecimal temperature,
                               @DecimalMin("0.3") @DecimalMax("500.0") BigDecimal weight,
                               @DecimalMin("20.0") @DecimalMax("260.0") BigDecimal height) {
}
