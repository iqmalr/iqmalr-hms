package org.iqmalr.hms.service.impl;

import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.BillingService;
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
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    @Override
    @EventListener
    @Transactional
    public void onEncounterStatusChanged(EncounterStatusChanged event) {
        if (event.to() == EncounterStatus.BILLING) {
            createInvoice(event.encounter());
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
        Payment payment = new Payment();
        payment.setInvoiceId(invoiceId);
        payment.setAmount(request.amount());
        payment.setMethod(request.method());
        payment.setReference(request.reference());
        payment.setCreatedBy(Current.userId());
        payments.saveAndFlush(payment);
        refresh(invoice);
        if (invoice.getStatus() == InvoiceStatus.PAID
                && encounterService.get(invoice.getEncounterId()).getStatus() == EncounterStatus.BILLING) {
            encounterService.transition(invoice.getEncounterId(), EncounterStatus.COMPLETED, null);
        }
        return toResponse(invoice);
    }

    @Override
    @Transactional
    public InvoiceResponse voidPayment(UUID paymentId, String reason) {
        UUID invoiceId = payments.findInvoiceIdById(paymentId).orElseThrow(() -> ApiException.notFound("Payment"));
        Invoice invoice = invoices.lockById(invoiceId).orElseThrow(() -> ApiException.notFound("Invoice"));
        Payment payment = payments.findById(paymentId).orElseThrow(() -> ApiException.notFound("Payment"));
        if (payment.getVoidedAt() != null) {
            throw ApiException.conflict("The payment is already voided");
        }
        payment.setVoidedAt(Instant.now());
        payment.setVoidedBy(Current.userId());
        payment.setVoidReason(reason);
        payments.saveAndFlush(payment);
        refresh(invoice);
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

    private void createInvoice(Encounter encounter) {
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
                encounter.getId(), List.of(OrderStatus.PERFORMED, OrderStatus.RESULTED))) {
            MedicalService service = services.findById(order.getServiceId())
                    .orElseThrow(() -> ApiException.conflict("An ordered service no longer exists"));
            lines.add(InvoiceItem.of(InvoiceItemType.SERVICE, order.getId(), service.getName(), 1, service.getPrice()));
        }

        prescriptions.findByEncounterId(encounter.getId())
                .filter(prescription -> prescription.getDispensedAt() != null)
                .map(Prescription::getId)
                .ifPresent(prescriptionId -> {
                    for (PrescriptionItem item : prescriptionItems.findByPrescriptionIdOrderByCreatedAt(prescriptionId)) {
                        String name = medicines.findById(item.getMedicineId()).map(Medicine::getName).orElse("Medicine");
                        long price = medicinePrices.findByMedicineId(item.getMedicineId()).map(MedicinePrice::getPrice)
                                .orElseThrow(() -> ApiException.conflict(name + " has no selling price at this facility"));
                        lines.add(InvoiceItem.of(InvoiceItemType.MEDICINE, item.getId(), name, item.getQuantity(), price));
                    }
                });

        long total = 0;
        for (InvoiceItem line : lines) {
            total = Math.addExact(total, line.getAmount());
        }
        Long sequence = jdbc.queryForObject("""
                INSERT INTO t_invoice_counter (facility_id, last_number) VALUES (?, 1)
                ON CONFLICT (facility_id) DO UPDATE SET last_number = t_invoice_counter.last_number + 1
                RETURNING last_number""", Long.class, encounter.getFacilityId());
        Invoice invoice = new Invoice();
        invoice.setEncounterId(encounter.getId());
        invoice.setPatientId(encounter.getPatientId());
        invoice.setInvoiceNumber("INV-%08d".formatted(Objects.requireNonNull(sequence)));
        invoice.setTotalAmount(total);
        invoice.setStatus(InvoiceStatus.UNPAID);
        invoices.saveAndFlush(invoice);
        for (InvoiceItem line : lines) {
            line.setInvoiceId(invoice.getId());
        }
        invoiceItems.saveAll(lines);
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
