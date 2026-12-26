package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.EncounterType;
import org.iqmalr.hms.constant.StockMovementType;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.MedicationAdministration;
import org.iqmalr.hms.entity.MedicationOrder;
import org.iqmalr.hms.entity.Medicine;
import org.iqmalr.hms.entity.StockBatch;
import org.iqmalr.hms.entity.StockMovement;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.MedicationOrderRequest;
import org.iqmalr.hms.model.response.MedicationOrderResponse;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.MedicationAdministrationRepository;
import org.iqmalr.hms.repository.MedicationOrderRepository;
import org.iqmalr.hms.repository.MedicinePriceRepository;
import org.iqmalr.hms.repository.MedicineRepository;
import org.iqmalr.hms.repository.PatientAllergyRepository;
import org.iqmalr.hms.repository.StockBatchRepository;
import org.iqmalr.hms.repository.StockMovementRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.AllergyCheck;
import org.iqmalr.hms.service.AuditService;
import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.MedicationService;
import org.iqmalr.hms.service.StockService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MedicationServiceImpl implements MedicationService {
    private final MedicationOrderRepository orders;
    private final MedicationAdministrationRepository administrations;
    private final EncounterRepository encounters;
    private final EncounterService encounterService;
    private final MedicineRepository medicines;
    private final MedicinePriceRepository prices;
    private final PatientAllergyRepository allergies;
    private final StockBatchRepository batches;
    private final StockService stockService;
    private final StockMovementRepository movements;
    private final AuditService audit;

    @Override
    @Transactional
    public MedicationOrder order(UUID encounterId, MedicationOrderRequest request) {
        Encounter encounter = lockStay(encounterId);
        encounterService.requireAssignedDoctor(encounter);
        Medicine medicine = medicines.findById(request.medicineId()).orElseThrow(() -> ApiException.notFound("Medicine"));
        if (prices.findByMedicineId(medicine.getId()).isEmpty()) {
            throw ApiException.conflict(medicine.getName() + " has no selling price at this facility");
        }
        boolean overridden = StringUtils.hasText(request.allergyOverrideReason());
        if (!overridden && allergies.findByPatientId(encounter.getPatientId()).stream()
                .anyMatch(allergy -> AllergyCheck.matches(allergy, medicine))) {
            throw ApiException.conflict("The patient is allergic to this medicine; set allergyOverrideReason to override");
        }
        MedicationOrder order = new MedicationOrder();
        order.setEncounterId(encounterId);
        order.setMedicineId(medicine.getId());
        order.setQuantity(request.quantity());
        order.setInstructions(request.instructions());
        order.setAllergyOverrideReason(overridden ? request.allergyOverrideReason() : null);
        order.setPrescriberId(Current.userId());
        return orders.save(order);
    }

    @Override
    @Transactional
    public MedicationAdministration administer(UUID orderId, UUID depotId) {
        stockService.requireDepot(depotId);
        lockStay(encounterIdOf(orderId));
        MedicationOrder order = activeOrder(orderId);
        MedicationAdministration administration = new MedicationAdministration();
        administration.setOrderId(orderId);
        administration.setQuantity(order.getQuantity());
        administration.setGivenBy(Current.userId());
        administrations.saveAndFlush(administration);
        takeFromStock(depotId, order.getMedicineId(), order.getQuantity(), administration.getId());
        return administration;
    }

    @Override
    @Transactional
    public MedicationOrder stop(UUID orderId, String reason) {
        Encounter encounter = lockStay(encounterIdOf(orderId));
        encounterService.requireAssignedDoctor(encounter);
        MedicationOrder order = activeOrder(orderId);
        order.setStoppedAt(Instant.now());
        order.setStoppedBy(Current.userId());
        order.setStopReason(reason);
        return orders.saveAndFlush(order);
    }

    @Override
    @Transactional
    public List<MedicationOrderResponse> list(UUID encounterId) {
        Encounter encounter = encounterService.get(encounterId);
        audit.record(AuditService.READ, "MedicationOrder", encounterId, encounter.getPatientId());
        List<MedicationOrder> ordered = orders.findByEncounterIdOrderByCreatedAt(encounterId);
        List<MedicationAdministration> given = administrationsOf(ordered);
        return ordered.stream()
                .map(order -> new MedicationOrderResponse(order,
                        given.stream().filter(dose -> dose.getOrderId().equals(order.getId())).toList()))
                .toList();
    }

    @Override
    @EventListener
    @Transactional
    public void onEncounterStatusChanged(EncounterStatusChanged event) {
        if (event.to() == EncounterStatus.CANCELLED
                && !administrationsOf(orders.findByEncounterIdOrderByCreatedAt(event.encounter().getId())).isEmpty()) {
            throw ApiException.conflict("Medication was already given; discharge the patient instead");
        }
    }

    private List<MedicationAdministration> administrationsOf(List<MedicationOrder> ordered) {
        return ordered.isEmpty() ? List.of()
                : administrations.findByOrderIdInOrderByCreatedAt(ordered.stream().map(MedicationOrder::getId).toList());
    }

    private void takeFromStock(UUID depotId, UUID medicineId, int quantity, UUID administrationId) {
        int remaining = quantity;
        for (StockBatch batch : batches.lockDispensable(depotId, List.of(medicineId), Current.today())) {
            if (remaining == 0) {
                break;
            }
            int taken = Math.min(remaining, batch.getQuantityOnHand());
            batch.setQuantityOnHand(batch.getQuantityOnHand() - taken);
            remaining -= taken;
            movements.save(StockMovement.of(batch.getId(), StockMovementType.DISPENSE, -taken, administrationId.toString(), null));
        }
        if (remaining > 0) {
            throw ApiException.conflict("Not enough unexpired stock: short by " + remaining);
        }
    }

    private Encounter lockStay(UUID encounterId) {
        Encounter encounter = encounters.lockById(encounterId).orElseThrow(() -> ApiException.notFound("Encounter"));
        if (encounter.getType() != EncounterType.IMP || encounter.getStatus() != EncounterStatus.IN_CONSULTATION) {
            throw ApiException.conflict("Medication orders work only during an inpatient stay");
        }
        return encounter;
    }

    private UUID encounterIdOf(UUID orderId) {
        return orders.findEncounterIdById(orderId).orElseThrow(() -> ApiException.notFound("Medication order"));
    }

    private MedicationOrder activeOrder(UUID orderId) {
        MedicationOrder order = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Medication order"));
        if (order.getStoppedAt() != null) {
            throw ApiException.conflict("The medication order is stopped");
        }
        return order;
    }
}
