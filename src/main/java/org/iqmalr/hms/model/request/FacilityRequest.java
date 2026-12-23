package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

public record FacilityRequest(@NotBlank @Size(max = 150) String name,
                              @Size(max = 500) String address,
                              @Size(max = 100) String satusehatOrganizationId,
                              @Size(max = 200) String satusehatClientId,
                              String satusehatClientSecret) {
}
