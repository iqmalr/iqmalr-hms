package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record MergeRequest(@NotNull UUID targetPatientId) {
}
