package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

public record DepartmentRequest(@NotBlank @Size(max = 100) String name, @Size(max = 100) String satusehatLocationId) {
}
