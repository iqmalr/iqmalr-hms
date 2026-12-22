package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;

public record AddendumRequest(@NotBlank String text) {
}
