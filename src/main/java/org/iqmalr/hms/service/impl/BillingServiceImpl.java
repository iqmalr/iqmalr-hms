package org.iqmalr.hms.service.impl;

import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.BillingService;
import org.iqmalr.hms.constant.Account;
import org.iqmalr.hms.constant.JournalSource;
import org.iqmalr.hms.event.MoneyMoved;
import org.iqmalr.hms.constant.InvoiceItemType;
import org.iqmalr.hms.constant.InvoiceStatus;
import org.iqmalr.hms.constant.PaymentMethod;
import org.iqmalr.hms.constant.ServiceCategory;
import org.iqmalr.hms.constant.OrderStatus;
import org.iqmalr.hms.entity.ServiceOrder;
import org.iqmalr.hms.repository.ServiceOrderRepository;
import org.iqmalr.hms.entity.Invoice;
import org.iqmalr.hms.entity.InvoiceItem;
import org.iqmalr.hms.entity.Payment;
import org.iqmalr.hms.repository.InvoiceItemRepository;
import org.iqmalr.hms.repository.InvoiceRepository;
import org.iqmalr.hms.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.DailySummary;
import org.iqmalr.hms.model.response.InvoiceResponse;
import org.iqmalr.hms.model.request.PaymentRequest;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.repository.ClinicalNoteRepository;
import org.iqmalr.hms.entity.Procedure;
import org.iqmalr.hms.repository.ProcedureRepository;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.entity.MedicalService;
import org.iqmalr.hms.repository.MedicalServiceRepository;
import org.iqmalr.hms.entity.Medicine;
import org.iqmalr.hms.entity.MedicinePrice;
import org.iqmalr.hms.repository.MedicinePriceRepository;
import org.iqmalr.hms.repository.MedicineRepository;
import org.iqmalr.hms.entity.Prescription;
import org.iqmalr.hms.entity.PrescriptionItem;
import org.iqmalr.hms.repository.PrescriptionItemRepository;
import org.iqmalr.hms.repository.PrescriptionRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import org.iqmalr.hms.constant.EncounterType;
import org.iqmalr.hms.entity.BedAssignment;
import org.iqmalr.hms.entity.MedicationAdministration;
import org.iqmalr.hms.entity.MedicationOrder;
import org.iqmalr.hms.entity.Room;
import org.iqmalr.hms.model.response.ChargesResponse;
import org.iqmalr.hms.repository.BedAssignmentRepository;
import org.iqmalr.hms.repository.BedRepository;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.MedicationAdministrationRepository;
import org.iqmalr.hms.repository.MedicationOrderRepository;
import org.iqmalr.hms.repository.RoomRepository;
import java.time.temporal.ChronoUnit;
import java.util.stream.Collectors;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BillingServiceImpl implements BillingService {
    private final InvoiceRepository invoices;
    private final InvoiceItemRepository invoiceItems;
    private final PaymentRepository payments;
    private final MedicalServiceRepository services;
    private final ClinicalNoteRepository notes;
    private final ProcedureRepository procedures;
    private final PrescriptionRepository prescriptions;
    private final PrescriptionItemRepository prescriptionItems;
    private final MedicineRepository medicines;
    private final MedicinePriceRepository medicinePrices;
    private final EncounterService encounterService;
    private final ServiceOrderRepository serviceOrders;
    private final JdbcTemplate jdbc;
    private final EncounterRepository encounters;
    private final EntityManager entityManager;
    private final BedAssignmentRepository bedAssignments;
    private final BedRepository beds;
    private final RoomRepository rooms;
    private final MedicationOrderRepository medicationOrders;
    private final MedicationAdministrationRepository administrations;
    private final ApplicationEventPublisher events;

    @Override
    @EventListener
    @Transactional
    public void onEncounterStatusChanged(EncounterStatusChanged event) {
        if (event.to() == EncounterStatus.BILLING) {
            createInvoice(event.encounter());
        }
        if (event.to() == EncounterStatus.CANCELLED && !unappliedDeposits(event.encounter().getId()).isEmpty()) {
            throw ApiException.conflict("Void the deposits before cancelling the encounter");
        }
    }

    @Override
    @Transactional
    public InvoiceResponse pay(UUID invoiceId, PaymentRequest request) {
        Invoice invoice = invoices.lockById(invoiceId).orElseThrow(() -> ApiException.notFound("Invoice"));
        long paid = payments.sumActiveByInvoiceId(invoiceId);
        long outstanding = invoice.getTotalAmount() - paid;
        if (request.amount() > outstanding) {
            throw ApiException.conflict("The payment exceeds the outstanding amount of " + outstanding);
        }
        Payment payment = newPayment(request.amount(), request.method(), request.reference());
        payment.setInvoiceId(invoiceId);
        payments.saveAndFlush(payment);
        journal(JournalSource.PAYMENT, payment, payment.getAmount());
        refresh(invoice);
        completeIfPaid(invoice);
        return toResponse(invoice);
    }

    @Override
    @Transactional
    public InvoiceResponse voidPayment(UUID paymentId, String reason) {
        Invoice invoice = payments.findInvoiceIdById(paymentId).map(this::lockInvoice).orElse(null);
        Payment payment = payments.findById(paymentId).orElseThrow(() -> ApiException.notFound("Payment"));
        if (invoice == null) {
            encounters.lockById(payment.getEncounterId()).orElseThrow(() -> ApiException.notFound("Encounter"));
            entityManager.refresh(payment);
            if (payment.getInvoiceId() != null) {
                invoice = lockInvoice(payment.getInvoiceId());
            }
        }
        if (payment.getVoidedAt() != null) {
            throw ApiException.conflict("The payment is already voided");
        }
        payment.setVoidedAt(Instant.now());
        payment.setVoidedBy(Current.userId());
        payment.setVoidReason(reason);
        payments.saveAndFlush(payment);
        journal(JournalSource.PAYMENT_VOID, payment, -payment.getAmount());
        if (invoice == null) {
            return null;
        }
        refresh(invoice);
        return toResponse(invoice);
    }

    @Override
    @Transactional
    public Payment deposit(UUID encounterId, PaymentRequest request) {
        Encounter encounter = encounters.lockById(encounterId).orElseThrow(() -> ApiException.notFound("Encounter"));
        if (encounter.getType() != EncounterType.IMP || encounter.getStatus() != EncounterStatus.IN_CONSULTATION) {
            throw ApiException.conflict("A deposit can be taken only during an inpatient stay");
        }
        Payment payment = newPayment(request.amount(), request.method(), request.reference());
        payment.setEncounterId(encounterId);
        payments.saveAndFlush(payment);
        journal(JournalSource.PAYMENT, payment, payment.getAmount());
        return payment;
    }

    @Override
    @Transactional(readOnly = true)
    public ChargesResponse charges(UUID encounterId) {
        List<InvoiceItem> lines = chargeLines(encounterService.get(encounterId));
        long deposited = unappliedDeposits(encounterId).stream().mapToLong(Payment::getAmount).sum();
        return new ChargesResponse(lines, total(lines), deposited);
    }

    @Override
    @Transactional
    public InvoiceResponse settle(UUID invoiceId, PaymentMethod refundMethod) {
        Invoice invoice = lockInvoice(invoiceId);
        refresh(invoice);
        if (invoice.getOutstandingAmount() > 0) {
            throw ApiException.conflict("The invoice still has an outstanding amount of " + invoice.getOutstandingAmount());
        }
        if (invoice.getOutstandingAmount() < 0) {
            Payment refund = newPayment(invoice.getOutstandingAmount(), refundMethod, "REFUND");
            refund.setInvoiceId(invoiceId);
            payments.saveAndFlush(refund);
            journal(JournalSource.PAYMENT, refund, refund.getAmount());
            refresh(invoice);
        }
        completeIfPaid(invoice);
        return toResponse(invoice);
    }

    @Override
    @Transactional(readOnly = true)
    public InvoiceResponse get(UUID invoiceId) {
        return toResponse(invoices.findById(invoiceId).orElseThrow(() -> ApiException.notFound("Invoice")));
    }

    @Override
    @Transactional(readOnly = true)
    public InvoiceResponse getByEncounter(UUID encounterId) {
        return toResponse(invoices.findByEncounterId(encounterId).orElseThrow(() -> ApiException.notFound("Invoice")));
    }

    @Override
    @Transactional(readOnly = true)
    public DailySummary dailySummary(LocalDate date) {
        LocalDate day = date == null ? Current.today() : date;
        List<Payment> dayPayments = payments.findCreatedBetween(
                day.atStartOfDay(Current.ZONE).toInstant(), day.plusDays(1).atStartOfDay(Current.ZONE).toInstant());
        Map<PaymentMethod, Long> totalByMethod = new EnumMap<>(PaymentMethod.class);
        List<Payment> voided = new ArrayList<>();
        long total = 0;
        for (Payment payment : dayPayments) {
            if (payment.getVoidedAt() != null) {
                voided.add(payment);
                continue;
            }
            totalByMethod.merge(payment.getMethod(), payment.getAmount(), Math::addExact);
            total = Math.addExact(total, payment.getAmount());
        }
        return new DailySummary(day, totalByMethod, total, voided);
    }

    private Invoice lockInvoice(UUID invoiceId) {
        return invoices.lockById(invoiceId).orElseThrow(() -> ApiException.notFound("Invoice"));
    }

    private Payment newPayment(long amount, PaymentMethod method, String reference) {
        Payment payment = new Payment();
        payment.setAmount(amount);
        payment.setMethod(method);
        payment.setReference(reference);
        payment.setCreatedBy(Current.userId());
        return payment;
    }

    private void journal(JournalSource source, Payment payment, long amount) {
        events.publishEvent(new MoneyMoved(source, payment.getId(),
                payment.getMethod() == PaymentMethod.CASH ? Account.CASH : Account.BANK,
                payment.getInvoiceId() == null ? Account.PATIENT_DEPOSITS : Account.RECEIVABLE, amount));
    }

    private void completeIfPaid(Invoice invoice) {
        if (invoice.getStatus() == InvoiceStatus.PAID
                && encounterService.get(invoice.getEncounterId()).getStatus() == EncounterStatus.BILLING) {
            encounterService.transition(invoice.getEncounterId(), EncounterStatus.COMPLETED, null);
        }
    }

    private List<Payment> unappliedDeposits(UUID encounterId) {
        return payments.findByEncounterIdAndInvoiceIdIsNullAndVoidedAtIsNull(encounterId);
    }

    private static long total(List<InvoiceItem> lines) {
        long total = 0;
        for (InvoiceItem line : lines) {
            total = Math.addExact(total, line.getAmount());
        }
        return total;
    }

    private void addRoomLines(UUID encounterId, List<InvoiceItem> lines) {
        List<BedAssignment> stay = bedAssignments.findByEncounterIdOrderByAssignedAt(encounterId);
        long charged = 0;
        for (BedAssignment assignment : stay) {
            Instant until = assignment.getReleasedAt() == null ? Instant.now() : assignment.getReleasedAt();
            long days = ChronoUnit.DAYS.between(LocalDate.ofInstant(assignment.getAssignedAt(), Current.ZONE),
                    LocalDate.ofInstant(until, Current.ZONE));
            if (days > 0) {
                lines.add(roomLine(assignment, Math.toIntExact(days)));
                charged += days;
            }
        }
        if (charged == 0 && !stay.isEmpty()) {
            lines.add(roomLine(stay.getLast(), 1));
        }
    }

    private InvoiceItem roomLine(BedAssignment assignment, int days) {
        String name = beds.findById(assignment.getBedId()).flatMap(bed -> rooms.findById(bed.getRoomId()))
                .map(Room::getName).orElse("Room");
        return InvoiceItem.of(InvoiceItemType.ROOM, assignment.getId(), name, days, assignment.getDailyRate());
    }

    private void addAdministeredMedicines(UUID encounterId, List<InvoiceItem> lines) {
        List<MedicationOrder> ordered = medicationOrders.findByEncounterIdOrderByCreatedAt(encounterId);
        if (ordered.isEmpty()) {
            return;
        }
        Map<UUID, Integer> given = administrations
                .findByOrderIdInOrderByCreatedAt(ordered.stream().map(MedicationOrder::getId).toList()).stream()
                .collect(Collectors.groupingBy(MedicationAdministration::getOrderId,
                        Collectors.summingInt(MedicationAdministration::getQuantity)));
        for (MedicationOrder order : ordered) {
            if (given.containsKey(order.getId())) {
                lines.add(medicineLine(order.getId(), order.getMedicineId(), given.get(order.getId())));
            }
        }
    }

    private InvoiceItem medicineLine(UUID sourceId, UUID medicineId, int quantity) {
        String name = medicines.findById(medicineId).map(Medicine::getName).orElse("Medicine");
        long price = medicinePrices.findByMedicineId(medicineId).map(MedicinePrice::getPrice)
                .orElseThrow(() -> ApiException.conflict(name + " has no selling price at this facility"));
        return InvoiceItem.of(InvoiceItemType.MEDICINE, sourceId, name, quantity, price);
    }

    private List<InvoiceItem> chargeLines(Encounter encounter) {
        List<InvoiceItem> lines = new ArrayList<>();
        MedicalService registrationFee = services.findFirstByCategory(ServiceCategory.REGISTRATION)
                .orElseThrow(() -> ApiException.conflict("This facility has no registration fee service"));
        lines.add(InvoiceItem.of(InvoiceItemType.REGISTRATION, registrationFee.getId(), registrationFee.getName(), 1, registrationFee.getPrice()));

        notes.findByEncounterId(encounter.getId()).ifPresent(note -> {
            for (Procedure procedure : procedures.findByNoteId(note.getId())) {
                MedicalService service = services.findById(procedure.getServiceId())
                        .orElseThrow(() -> ApiException.conflict("A procedure's service no longer exists"));
                lines.add(InvoiceItem.of(InvoiceItemType.SERVICE, procedure.getId(), service.getName(), procedure.getQuantity(), service.getPrice()));
            }
        });

        for (ServiceOrder order : serviceOrders.findByEncounterIdAndStatusInOrderByCreatedAt(
                encounter.getId(), List.of(OrderStatus.PERFORMED, OrderStatus.RESULTED, OrderStatus.VALIDATED))) {
            MedicalService service = services.findById(order.getServiceId())
                    .orElseThrow(() -> ApiException.conflict("An ordered service no longer exists"));
            lines.add(InvoiceItem.of(InvoiceItemType.SERVICE, order.getId(), service.getName(), 1, service.getPrice()));
        }

        prescriptions.findByEncounterId(encounter.getId())
                .filter(prescription -> prescription.getDispensedAt() != null)
                .map(Prescription::getId)
                .ifPresent(prescriptionId -> {
                    for (PrescriptionItem item : prescriptionItems.findByPrescriptionIdOrderByCreatedAt(prescriptionId)) {
                        lines.add(medicineLine(item.getId(), item.getMedicineId(), item.getQuantity()));
                    }
                });

        addRoomLines(encounter.getId(), lines);
        addAdministeredMedicines(encounter.getId(), lines);
        return lines;
    }

    private void createInvoice(Encounter encounter) {
        List<InvoiceItem> lines = chargeLines(encounter);
        Long sequence = jdbc.queryForObject("""
                INSERT INTO t_invoice_counter (facility_id, last_number) VALUES (?, 1)
                ON CONFLICT (facility_id) DO UPDATE SET last_number = t_invoice_counter.last_number + 1
                RETURNING last_number""", Long.class, encounter.getFacilityId());
        Invoice invoice = new Invoice();
        invoice.setEncounterId(encounter.getId());
        invoice.setPatientId(encounter.getPatientId());
        invoice.setInvoiceNumber("INV-%08d".formatted(Objects.requireNonNull(sequence)));
        invoice.setTotalAmount(total(lines));
        invoice.setStatus(InvoiceStatus.UNPAID);
        invoices.saveAndFlush(invoice);
        for (InvoiceItem line : lines) {
            line.setInvoiceId(invoice.getId());
        }
        invoiceItems.saveAll(lines);
        events.publishEvent(new MoneyMoved(JournalSource.INVOICE, invoice.getId(),
                Account.RECEIVABLE, Account.REVENUE, invoice.getTotalAmount()));
        List<Payment> deposits = unappliedDeposits(encounter.getId());
        if (!deposits.isEmpty()) {
            deposits.forEach(deposit -> deposit.setInvoiceId(invoice.getId()));
            payments.saveAllAndFlush(deposits);
            events.publishEvent(new MoneyMoved(JournalSource.DEPOSIT_APPLIED, invoice.getId(), Account.PATIENT_DEPOSITS,
                    Account.RECEIVABLE, deposits.stream().mapToLong(Payment::getAmount).sum()));
            refresh(invoice);
        }
    }

    private void refresh(Invoice invoice) {
        long paid = payments.sumActiveByInvoiceId(invoice.getId());
        invoice.setPaidAmount(paid);
        invoice.setStatus(paid == 0 ? InvoiceStatus.UNPAID
                : paid < invoice.getTotalAmount() ? InvoiceStatus.PARTIALLY_PAID : InvoiceStatus.PAID);
        invoices.saveAndFlush(invoice);
    }

    private InvoiceResponse toResponse(Invoice invoice) {
        return new InvoiceResponse(invoice, invoiceItems.findByInvoiceIdOrderByCreatedAt(invoice.getId()),
                payments.findByInvoiceIdOrderByCreatedAt(invoice.getId()));
    }
}
