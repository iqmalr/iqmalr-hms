package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.Account;
import org.iqmalr.hms.constant.JournalSource;
import org.iqmalr.hms.constant.PurchaseOrderStatus;
import org.iqmalr.hms.event.MoneyMoved;
import org.iqmalr.hms.entity.PurchaseOrder;
import org.iqmalr.hms.entity.PurchaseOrderItem;
import org.iqmalr.hms.entity.Supplier;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.PurchaseOrderRequest;
import org.iqmalr.hms.model.request.ReceiveRequest;
import org.iqmalr.hms.model.request.SupplierRequest;
import org.iqmalr.hms.model.response.PurchaseOrderResponse;
import org.iqmalr.hms.repository.MedicineRepository;
import org.iqmalr.hms.repository.PurchaseOrderItemRepository;
import org.iqmalr.hms.repository.PurchaseOrderRepository;
import org.iqmalr.hms.repository.SupplierRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.ProcurementService;
import org.iqmalr.hms.service.StockService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProcurementServiceImpl implements ProcurementService {
    private final SupplierRepository suppliers;
    private final PurchaseOrderRepository orders;
    private final PurchaseOrderItemRepository items;
    private final MedicineRepository medicines;
    private final StockService stock;
    private final ApplicationEventPublisher events;

    @Override
    @Transactional(readOnly = true)
    public List<Supplier> suppliers() {
        return suppliers.findAllByOrderByName();
    }

    @Override
    @Transactional
    public Supplier createSupplier(SupplierRequest request) {
        Supplier supplier = new Supplier();
        supplier.setName(request.name().trim());
        supplier.setPhone(request.phone());
        return suppliers.saveAndFlush(supplier);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PurchaseOrderResponse> orders() {
        List<PurchaseOrder> found = orders.findAllByOrderByCreatedAtDesc();
        var byOrder = items.findByOrderIdInOrderByCreatedAt(found.stream().map(PurchaseOrder::getId).toList()).stream()
                .collect(Collectors.groupingBy(PurchaseOrderItem::getOrderId));
        return found.stream()
                .map(order -> new PurchaseOrderResponse(order, byOrder.getOrDefault(order.getId(), List.of())))
                .toList();
    }

    @Override
    @Transactional
    public PurchaseOrderResponse order(PurchaseOrderRequest request) {
        if (!suppliers.existsById(request.supplierId())) {
            throw ApiException.notFound("Supplier");
        }
        if (request.items().stream().map(PurchaseOrderRequest.Item::medicineId).distinct().count() != request.items().size()) {
            throw ApiException.badRequest("A medicine can appear only once in a purchase order");
        }
        PurchaseOrder order = new PurchaseOrder();
        order.setSupplierId(request.supplierId());
        order.setStatus(PurchaseOrderStatus.ORDERED);
        order.setOrderedBy(Current.userId());
        UUID orderId = orders.save(order).getId();
        return new PurchaseOrderResponse(order, request.items().stream().map(line -> item(orderId, line)).toList());
    }

    @Override
    @Transactional
    public PurchaseOrderResponse receive(UUID orderId, ReceiveRequest request) {
        PurchaseOrder order = openOrder(orderId);
        List<PurchaseOrderItem> lines = itemsOf(orderId);
        PurchaseOrderItem line = lines.stream()
                .filter(candidate -> candidate.getMedicineId().equals(request.medicineId()))
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("The medicine is not in this purchase order"));
        int outstanding = line.getQuantity() - line.getReceivedQuantity();
        if (request.quantity() > outstanding) {
            throw ApiException.conflict("Only " + outstanding + " left to receive");
        }
        line.setReceivedQuantity(line.getReceivedQuantity() + request.quantity());
        stock.receive(request, orderId.toString());
        events.publishEvent(new MoneyMoved(JournalSource.GOODS_RECEIPT, orderId, Account.INVENTORY, Account.PAYABLE,
                Math.multiplyExact(line.getUnitPrice(), request.quantity())));
        if (lines.stream().allMatch(candidate -> candidate.getReceivedQuantity() == candidate.getQuantity())) {
            order.setStatus(PurchaseOrderStatus.RECEIVED);
        }
        return new PurchaseOrderResponse(order, lines);
    }

    @Override
    @Transactional
    public PurchaseOrderResponse cancel(UUID orderId) {
        PurchaseOrder order = openOrder(orderId);
        order.setStatus(PurchaseOrderStatus.CANCELLED);
        return new PurchaseOrderResponse(order, itemsOf(orderId));
    }

    private PurchaseOrderItem item(UUID orderId, PurchaseOrderRequest.Item line) {
        if (!medicines.existsById(line.medicineId())) {
            throw ApiException.notFound("Medicine");
        }
        PurchaseOrderItem item = new PurchaseOrderItem();
        item.setOrderId(orderId);
        item.setMedicineId(line.medicineId());
        item.setQuantity(line.quantity());
        item.setUnitPrice(line.unitPrice());
        return items.save(item);
    }

    private List<PurchaseOrderItem> itemsOf(UUID orderId) {
        return items.findByOrderIdInOrderByCreatedAt(List.of(orderId));
    }

    private PurchaseOrder openOrder(UUID orderId) {
        PurchaseOrder order = orders.lockById(orderId).orElseThrow(() -> ApiException.notFound("Purchase order"));
        if (order.getStatus() != PurchaseOrderStatus.ORDERED) {
            throw ApiException.conflict("The purchase order is " + order.getStatus());
        }
        return order;
    }
}
