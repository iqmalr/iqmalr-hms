package org.iqmalr.hms.model.request;

import org.iqmalr.hms.constant.PractitionerType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

public record PractitionerRequest(@NotBlank @Size(max = 150) String name,
                                  @NotNull PractitionerType type,
                                  UUID userId,
                                  @Size(max = 100) String satusehatPractitionerId) {
}
