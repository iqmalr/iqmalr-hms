package org.iqmalr.hms.model.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import org.iqmalr.hms.constant.Account;

import java.time.LocalDate;
import java.util.List;

public record JournalRequest(@NotNull @PastOrPresent LocalDate date,
                             @NotBlank @Size(max = 500) String description,
                             @NotNull @Size(min = 2) List<@NotNull @Valid Line> lines) {
    public record Line(@NotNull Account account, @Min(0) long debit, @Min(0) long credit) {
    }
}
