package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.OrderStatus;
import org.iqmalr.hms.constant.ServiceCategory;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.MedicalService;
import org.iqmalr.hms.entity.ServiceOrder;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.MedicalServiceRepository;
import org.iqmalr.hms.repository.ServiceOrderRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.AuditService;
import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.ServiceOrderService;
import org.springframework.context.event.EventListener;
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

    @Override
    @Transactional
    public ServiceOrder order(UUID encounterId, UUID serviceId) {
        Encounter encounter = lockEncounter(encounterId);
        requireInConsultation(encounter);
        encounterService.requireAssignedDoctor(encounter);
        MedicalService service = services.findById(serviceId).orElseThrow(() -> ApiException.notFound("Service"));
        if (service.getCategory() != ServiceCategory.LABORATORY && service.getCategory() != ServiceCategory.RADIOLOGY) {
            throw ApiException.badRequest(service.getName() + " cannot be ordered");
        }
        ServiceOrder order = new ServiceOrder();
        order.setEncounterId(encounterId);
        order.setServiceId(serviceId);
        order.setStatus(OrderStatus.ORDERED);
        order.setOrderedBy(Current.userId());
        return orders.save(order);
    }

    @Override
    @Transactional
    public ServiceOrder perform(UUID orderId) {
        Encounter encounter = lockEncounterOfOrder(orderId);
        requireInConsultation(encounter);
        ServiceOrder order = find(orderId, OrderStatus.ORDERED);
        order.setStatus(OrderStatus.PERFORMED);
        order.setPerformedBy(Current.userId());
        order.setPerformedAt(Instant.now());
        return orders.saveAndFlush(order);
    }

    @Override
    @Transactional
    public ServiceOrder recordResult(UUID orderId, String result) {
        Encounter encounter = lockEncounterOfOrder(orderId);
        if (encounter.getStatus() == EncounterStatus.CANCELLED) {
            throw ApiException.conflict("The encounter is cancelled");
        }
        ServiceOrder order = find(orderId, OrderStatus.PERFORMED);
        order.setStatus(OrderStatus.RESULTED);
        order.setResult(result);
        order.setResultedBy(Current.userId());
        order.setResultedAt(Instant.now());
        return orders.saveAndFlush(order);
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

    private ServiceOrder find(UUID orderId, OrderStatus required) {
        ServiceOrder order = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Service order"));
        if (order.getStatus() != required) {
            throw ApiException.conflict("The service order is " + order.getStatus() + ", not " + required);
        }
        return order;
    }

    private static void requireInConsultation(Encounter encounter) {
        if (encounter.getStatus() != EncounterStatus.IN_CONSULTATION) {
            throw ApiException.conflict("The encounter is not IN_CONSULTATION");
        }
    }
}
