package org.iqmalr.hms.service.impl;

import java.util.Arrays;
import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.PrescriptionService;
import org.iqmalr.hms.constant.StockMovementType;
import org.iqmalr.hms.entity.DispenseItem;
import org.iqmalr.hms.entity.Medicine;
import org.iqmalr.hms.entity.Prescription;
import org.iqmalr.hms.entity.PrescriptionItem;
import org.iqmalr.hms.entity.StockBatch;
import org.iqmalr.hms.entity.StockMovement;
import org.iqmalr.hms.repository.DispenseItemRepository;
import org.iqmalr.hms.repository.MedicinePriceRepository;
import org.iqmalr.hms.repository.MedicineRepository;
import org.iqmalr.hms.repository.PrescriptionItemRepository;
import org.iqmalr.hms.repository.PrescriptionRepository;
import org.iqmalr.hms.repository.StockBatchRepository;
import org.iqmalr.hms.repository.StockMovementRepository;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.entity.PatientAllergy;
import org.iqmalr.hms.repository.PatientAllergyRepository;
import org.iqmalr.hms.model.response.AllergyConflict;
import org.iqmalr.hms.model.request.PrescriptionItemRequest;
import org.iqmalr.hms.model.request.PrescriptionRequest;
import org.iqmalr.hms.model.response.PrescriptionResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PrescriptionServiceImpl implements PrescriptionService {
    private final PrescriptionRepository prescriptions;
    private final PrescriptionItemRepository items;
    private final DispenseItemRepository dispenseItems;
    private final MedicineRepository medicines;
    private final MedicinePriceRepository prices;
    private final StockBatchRepository batches;
    private final StockMovementRepository movements;
    private final PatientAllergyRepository allergies;
    private final EncounterService encounterService;

    @Override
    @Transactional
    public PrescriptionResponse save(UUID encounterId, PrescriptionRequest request) {
        Encounter encounter = encounterService.get(encounterId);
        if (encounter.getStatus() != EncounterStatus.IN_CONSULTATION) {
            throw ApiException.conflict("The prescription can be changed only while the encounter is IN_CONSULTATION");
        }
        encounterService.requireAssignedDoctor(encounter);

        Map<UUID, Medicine> medicineById = new HashMap<>();
        for (PrescriptionItemRequest item : request.items()) {
            Medicine medicine = medicines.findById(item.medicineId()).orElseThrow(() -> ApiException.notFound("Medicine"));
            if (prices.findByMedicineId(medicine.getId()).isEmpty()) {
                throw ApiException.conflict(medicine.getName() + " has no selling price at this facility");
            }
            medicineById.put(medicine.getId(), medicine);
        }
        rejectAllergens(encounter.getPatientId(), request.items(), medicineById);

        Prescription prescription = prescriptions.findByEncounterId(encounterId).orElseGet(() -> {
            Prescription created = new Prescription();
            created.setEncounterId(encounterId);
            created.setPrescriberId(Current.userId());
            return prescriptions.saveAndFlush(created);
        });
        validateCompounds(request.items());
        items.deleteByPrescriptionId(prescription.getId());
        for (PrescriptionItemRequest requested : request.items()) {
            PrescriptionItem item = new PrescriptionItem();
            item.setPrescriptionId(prescription.getId());
            item.setMedicineId(requested.medicineId());
            item.setQuantity(requested.quantity());
            item.setInstructions(requested.instructions());
            item.setCompoundGroup(requested.compoundGroup());
            item.setCompoundQuantity(requested.compoundQuantity());
            item.setCompoundForm(requested.compoundForm());
            item.setAllergyOverrideReason(StringUtils.hasText(requested.allergyOverrideReason()) ? requested.allergyOverrideReason() : null);
            items.save(item);
        }
        return toResponse(prescription);
    }

    private static void validateCompounds(List<PrescriptionItemRequest> requested) {
        Map<String, List<Object>> outputs = new HashMap<>();
        for (PrescriptionItemRequest item : requested) {
            List<Object> output = Arrays.asList(item.compoundQuantity(), item.compoundForm());
            boolean hasOutput = item.compoundQuantity() != null || item.compoundForm() != null;
            if (hasOutput && (!StringUtils.hasText(item.compoundGroup()) || item.compoundQuantity() == null || item.compoundForm() == null)) {
                throw ApiException.badRequest("compoundQuantity and compoundForm go together and require compoundGroup");
            }
            if (StringUtils.hasText(item.compoundGroup())) {
                List<Object> first = outputs.putIfAbsent(item.compoundGroup(), output);
                if (first != null && !first.equals(output)) {
                    throw ApiException.badRequest("Items of one compoundGroup must have the same compoundQuantity and compoundForm");
                }
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PrescriptionResponse get(UUID encounterId) {
        return toResponse(prescriptions.findByEncounterId(encounterId).orElseThrow(() -> ApiException.notFound("Prescription")));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasItems(UUID encounterId) {
        return prescriptions.findByEncounterId(encounterId)
                .map(prescription -> items.existsByPrescriptionId(prescription.getId()))
                .orElse(false);
    }

    @Override
    @Transactional
    public PrescriptionResponse dispense(UUID encounterId) {
        Encounter encounter = encounterService.get(encounterId);
        if (encounter.getStatus() != EncounterStatus.PHARMACY) {
            throw ApiException.conflict("The prescription can be dispensed only while the encounter is PHARMACY");
        }
        Prescription prescription = prescriptions.lockByEncounterId(encounterId).orElseThrow(() -> ApiException.notFound("Prescription"));
        if (prescription.getDispensedAt() != null) {
            throw ApiException.conflict("The prescription was already dispensed");
        }
        List<PrescriptionItem> prescribed = items.findByPrescriptionIdOrderByCreatedAt(prescription.getId());
        List<StockBatch> candidates = batches.lockDispensable(
                prescribed.stream().map(PrescriptionItem::getMedicineId).distinct().toList(), Current.today());

        List<DispenseItem> taken = new ArrayList<>();
        List<StockMovement> written = new ArrayList<>();
        for (PrescriptionItem item : prescribed) {
            int remaining = item.getQuantity();
            for (StockBatch batch : candidates) {
                if (remaining == 0) {
                    break;
                }
                if (!batch.getMedicineId().equals(item.getMedicineId()) || batch.getQuantityOnHand() == 0) {
                    continue;
                }
                int quantity = Math.min(remaining, batch.getQuantityOnHand());
                batch.setQuantityOnHand(batch.getQuantityOnHand() - quantity);
                remaining -= quantity;
                DispenseItem dispenseItem = new DispenseItem();
                dispenseItem.setPrescriptionItemId(item.getId());
                dispenseItem.setBatchId(batch.getId());
                dispenseItem.setQuantity(quantity);
                taken.add(dispenseItem);
                written.add(StockMovement.of(batch.getId(), StockMovementType.DISPENSE, -quantity, prescription.getId().toString(), null));
            }
            if (remaining > 0) {
                String name = medicines.findById(item.getMedicineId()).map(Medicine::getName).orElse(item.getMedicineId().toString());
                throw ApiException.conflict("Not enough unexpired stock for " + name + ": short by " + remaining);
            }
        }
        dispenseItems.saveAll(taken);
        movements.saveAll(written);
        prescription.setDispensedAt(Instant.now());
        prescription.setDispensedBy(Current.userId());
        prescriptions.saveAndFlush(prescription);
        encounterService.transition(encounterId, EncounterStatus.BILLING, null);
        return toResponse(prescription);
    }

    private void rejectAllergens(UUID patientId, List<PrescriptionItemRequest> requested, Map<UUID, Medicine> medicineById) {
        List<PatientAllergy> patientAllergies = allergies.findByPatientId(patientId);
        List<AllergyConflict> conflicts = new ArrayList<>();
        for (PrescriptionItemRequest item : requested) {
            if (StringUtils.hasText(item.allergyOverrideReason())) {
                continue;
            }
            Medicine medicine = medicineById.get(item.medicineId());
            patientAllergies.stream()
                    .filter(allergy -> matches(allergy, medicine))
                    .findFirst()
                    .ifPresent(allergy -> conflicts.add(new AllergyConflict(medicine.getId(), medicine.getName(),
                            allergy.getSubstanceText() == null ? medicine.getName() : allergy.getSubstanceText())));
        }
        if (!conflicts.isEmpty()) {
            throw ApiException.conflict("The patient is allergic to a prescribed medicine; set allergyOverrideReason on the item to override", conflicts);
        }
    }

    private static boolean matches(PatientAllergy allergy, Medicine medicine) {
        if (medicine.getId().equals(allergy.getMedicineId())) {
            return true;
        }
        if (allergy.getSubstanceText() == null) {
            return false;
        }
        String substance = allergy.getSubstanceText().toLowerCase();
        String name = medicine.getName().toLowerCase();
        return name.contains(substance) || substance.contains(name);
    }

    private PrescriptionResponse toResponse(Prescription prescription) {
        List<PrescriptionItem> prescribed = items.findByPrescriptionIdOrderByCreatedAt(prescription.getId());
        List<DispenseItem> dispensed = prescribed.isEmpty() ? List.of()
                : dispenseItems.findByPrescriptionItemIdIn(prescribed.stream().map(PrescriptionItem::getId).toList());
        return new PrescriptionResponse(prescription, prescribed, dispensed);
    }
}
