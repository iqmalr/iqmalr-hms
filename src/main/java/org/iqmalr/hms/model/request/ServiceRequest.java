package org.iqmalr.hms.model.request;

import org.iqmalr.hms.constant.ServiceCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

public record ServiceRequest(@NotBlank @Size(max = 150) String name,
                             @NotNull ServiceCategory category,
                             @PositiveOrZero long price,
                             @Size(max = 10) String icd9Code,
                             @Size(max = 20) String loincCode) {
}
