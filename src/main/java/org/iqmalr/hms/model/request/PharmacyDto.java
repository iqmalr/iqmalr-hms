package org.iqmalr.hms.model.request;

import org.iqmalr.hms.entity.DispenseItem;
import org.iqmalr.hms.entity.Prescription;
import org.iqmalr.hms.entity.PrescriptionItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class PharmacyDto {
    private PharmacyDto() {
    }

    public record MedicineRequest(@NotBlank @Size(max = 200) String name,
                                  @NotBlank @Size(max = 30) String unit,
                                  @Size(max = 30) String kfaCode) {
    }

    public record PriceRequest(@PositiveOrZero long price) {
    }

    public record ReceiveRequest(@NotNull UUID medicineId,
                                 @NotBlank @Size(max = 50) String batchNumber,
                                 @NotNull @Future LocalDate expiryDate,
                                 @Min(1) int quantity) {
    }

    public record AdjustRequest(int quantity, @NotBlank @Size(max = 500) String reason) {
    }

    public record PrescriptionItemRequest(@NotNull UUID medicineId,
                                          @Min(1) int quantity,
                                          @Size(max = 500) String instructions,
                                          @Size(max = 50) String compoundGroup,
                                          @Size(max = 500) String allergyOverrideReason) {
    }

    public record PrescriptionRequest(@NotNull @Valid List<PrescriptionItemRequest> items) {
    }

    public record PrescriptionResponse(Prescription prescription, List<PrescriptionItem> items, List<DispenseItem> dispensed) {
    }

    public record AllergyConflict(UUID medicineId, String medicineName, String allergy) {
    }
}
