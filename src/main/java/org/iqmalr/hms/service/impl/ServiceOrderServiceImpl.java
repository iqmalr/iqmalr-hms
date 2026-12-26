package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.OrderStatus;
import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.constant.ServiceCategory;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.MedicalService;
import org.iqmalr.hms.entity.ServiceOrder;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.event.LabResultValidated;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.MedicalServiceRepository;
import org.iqmalr.hms.repository.ServiceOrderRepository;
import org.iqmalr.hms.repository.SurgeryBookingRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.AuditService;
import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.ServiceOrderService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ServiceOrderServiceImpl implements ServiceOrderService {
    private final ServiceOrderRepository orders;
    private final EncounterRepository encounters;
    private final MedicalServiceRepository services;
    private final EncounterService encounterService;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final JdbcTemplate jdbc;
    private final SurgeryBookingRepository surgeryBookings;

    @Override
    @Transactional
    public ServiceOrder order(UUID encounterId, UUID serviceId) {
        Encounter encounter = lockEncounter(encounterId);
        requireInConsultation(encounter);
        encounterService.requireAssignedDoctor(encounter);
        MedicalService service = services.findById(serviceId).orElseThrow(() -> ApiException.notFound("Service"));
        if (service.getCategory() != ServiceCategory.LABORATORY && service.getCategory() != ServiceCategory.RADIOLOGY
                && service.getCategory() != ServiceCategory.SURGERY) {
            throw ApiException.badRequest(service.getName() + " cannot be ordered");
        }
        ServiceOrder order = new ServiceOrder();
        order.setEncounterId(encounterId);
        order.setServiceId(serviceId);
        order.setCategory(service.getCategory());
        order.setStatus(OrderStatus.ORDERED);
        order.setOrderedBy(Current.userId());
        if (service.getCategory() == ServiceCategory.RADIOLOGY) {
            order.setAccessionNumber(jdbc.queryForObject(
                    "SELECT 'R' || lpad(nextval('seq_accession_number')::text, 11, '0')", String.class));
        }
        return orders.save(order);
    }

    @Override
    @Transactional
    public ServiceOrder perform(UUID orderId, String specimen, String specimenCode) {
        Encounter encounter = lockEncounterOfOrder(orderId);
        requireInConsultation(encounter);
        ServiceOrder order = find(orderId, OrderStatus.ORDERED);
        requireAllowedCategory(order);
        if (order.getCategory() == ServiceCategory.LABORATORY) {
            if (specimen == null || specimen.isBlank()) {
                throw ApiException.badRequest("A laboratory order needs the specimen type");
            }
            order.setSpecimen(specimen);
            order.setSpecimenCode(specimenCode);
        }
        if (order.getCategory() == ServiceCategory.SURGERY && !surgeryBookings.existsByOrderId(orderId)) {
            throw ApiException.conflict("Book the surgery into a theatre first");
        }
        order.setStatus(OrderStatus.PERFORMED);
        order.setPerformedBy(Current.userId());
        order.setPerformedAt(Instant.now());
        return orders.saveAndFlush(order);
    }

    @Override
    @Transactional
    public ServiceOrder recordResult(UUID orderId, String result, String impression) {
        Encounter encounter = lockEncounterOfOrder(orderId);
        requireNotCancelled(encounter);
        ServiceOrder order = find(orderId);
        requireAllowedCategory(order);
        if (order.getCategory() == ServiceCategory.RADIOLOGY) {
            requireRadiologyReport(impression);
            order.setImpression(impression);
        }
        if (order.getCategory() == ServiceCategory.SURGERY && !Current.hasRole(Role.DOCTOR)) {
            throw ApiException.forbidden("Only a doctor can write an operative report");
        }
        if (order.getStatus() != OrderStatus.RESULTED) {
            requireStatus(order, OrderStatus.PERFORMED);
        }
        order.setStatus(OrderStatus.RESULTED);
        order.setResult(result);
        order.setResultedBy(Current.userId());
        order.setResultedAt(Instant.now());
        return orders.saveAndFlush(order);
    }

    @Override
    @Transactional
    public ServiceOrder validate(UUID orderId) {
        requireNotCancelled(lockEncounterOfOrder(orderId));
        ServiceOrder order = find(orderId, OrderStatus.RESULTED);
        order.setStatus(OrderStatus.VALIDATED);
        order.setValidatedBy(Current.userId());
        order.setValidatedAt(Instant.now());
        ServiceOrder validated = orders.saveAndFlush(order);
        if (order.getCategory() == ServiceCategory.LABORATORY) {
            events.publishEvent(new LabResultValidated(order.getEncounterId()));
        }
        return validated;
    }

    @Override
    @Transactional
    public ServiceOrder cancel(UUID orderId, String reason) {
        Encounter encounter = lockEncounterOfOrder(orderId);
        requireInConsultation(encounter);
        encounterService.requireAssignedDoctor(encounter);
        ServiceOrder order = find(orderId, OrderStatus.ORDERED);
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelReason(reason);
        surgeryBookings.deleteByOrderId(orderId);
        return orders.saveAndFlush(order);
    }

    @Override
    @Transactional
    public List<ServiceOrder> list(UUID encounterId) {
        Encounter encounter = encounterService.get(encounterId);
        audit.record(AuditService.READ, "ServiceOrder", encounterId, encounter.getPatientId());
        return orders.findByEncounterIdOrderByCreatedAt(encounterId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceOrder> laboratoryWorklist() {
        return orders.findByCategoryAndStatusInOrderByCreatedAt(
                ServiceCategory.LABORATORY, List.of(OrderStatus.ORDERED, OrderStatus.PERFORMED));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceOrder> radiologyWorklist() {
        return orders.findByCategoryAndStatusInOrderByCreatedAt(
                ServiceCategory.RADIOLOGY, List.of(OrderStatus.ORDERED, OrderStatus.PERFORMED));
    }

    @Override
    @EventListener
    @Transactional
    public void onEncounterStatusChanged(EncounterStatusChanged event) {
        if (event.from() == EncounterStatus.IN_CONSULTATION && event.to() != EncounterStatus.CANCELLED
                && orders.existsByEncounterIdAndStatus(event.encounter().getId(), OrderStatus.ORDERED)) {
            throw ApiException.conflict("Perform or cancel the open service orders first");
        }
    }

    private Encounter lockEncounter(UUID encounterId) {
        return encounters.lockById(encounterId).orElseThrow(() -> ApiException.notFound("Encounter"));
    }

    private Encounter lockEncounterOfOrder(UUID orderId) {
        return lockEncounter(orders.findEncounterIdById(orderId).orElseThrow(() -> ApiException.notFound("Service order")));
    }

    private ServiceOrder find(UUID orderId) {
        return orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Service order"));
    }

    private ServiceOrder find(UUID orderId, OrderStatus required) {
        ServiceOrder order = find(orderId);
        requireStatus(order, required);
        return order;
    }

    private static void requireStatus(ServiceOrder order, OrderStatus required) {
        if (order.getStatus() != required) {
            throw ApiException.conflict("The service order is " + order.getStatus() + ", not " + required);
        }
    }

    private static void requireAllowedCategory(ServiceOrder order) {
        boolean departmentStaff = order.getCategory() == ServiceCategory.LABORATORY && Current.hasRole(Role.LAB)
                || order.getCategory() == ServiceCategory.RADIOLOGY && Current.hasRole(Role.RADIOLOGY);
        if (!departmentStaff && !Current.hasRole(Role.NURSE) && !Current.hasRole(Role.DOCTOR)) {
            throw ApiException.forbidden("Laboratory and radiology staff only handle their own orders");
        }
    }

    private static void requireRadiologyReport(String impression) {
        if (!Current.hasRole(Role.DOCTOR)) {
            throw ApiException.forbidden("Only a doctor can write a radiology report");
        }
        if (impression == null || impression.isBlank()) {
            throw ApiException.badRequest("A radiology report needs an impression");
        }
    }

    private static void requireNotCancelled(Encounter encounter) {
        if (encounter.getStatus() == EncounterStatus.CANCELLED) {
            throw ApiException.conflict("The encounter is cancelled");
        }
    }

    private static void requireInConsultation(Encounter encounter) {
        if (encounter.getStatus() != EncounterStatus.IN_CONSULTATION) {
            throw ApiException.conflict("The encounter is not IN_CONSULTATION");
        }
    }
}
