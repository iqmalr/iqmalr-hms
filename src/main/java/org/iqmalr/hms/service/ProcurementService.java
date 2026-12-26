package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.Supplier;
import org.iqmalr.hms.model.request.PurchaseOrderRequest;
import org.iqmalr.hms.model.request.ReceiveRequest;
import org.iqmalr.hms.model.request.SupplierRequest;
import org.iqmalr.hms.model.response.PurchaseOrderResponse;

import java.util.List;
import java.util.UUID;

public interface ProcurementService {
    List<Supplier> suppliers();

    Supplier createSupplier(SupplierRequest request);

    List<PurchaseOrderResponse> orders();

    PurchaseOrderResponse order(PurchaseOrderRequest request);

    PurchaseOrderResponse receive(UUID orderId, ReceiveRequest request);

    PurchaseOrderResponse cancel(UUID orderId);
}
