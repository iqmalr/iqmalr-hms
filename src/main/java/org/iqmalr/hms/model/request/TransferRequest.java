package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record TransferRequest(@NotNull UUID bedId) {
}
