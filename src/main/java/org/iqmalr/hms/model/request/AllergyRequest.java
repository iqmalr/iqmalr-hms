package org.iqmalr.hms.model.request;

import org.iqmalr.hms.constant.AllergyCategory;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record AllergyRequest(UUID medicineId, @Size(max = 200) String substanceText, @Size(max = 500) String note,
                             @Size(max = 20) String snomedCode, AllergyCategory category) {
}
