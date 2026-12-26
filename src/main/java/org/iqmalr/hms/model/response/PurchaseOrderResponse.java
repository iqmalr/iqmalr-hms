package org.iqmalr.hms.model.response;

import org.iqmalr.hms.entity.PurchaseOrder;
import org.iqmalr.hms.entity.PurchaseOrderItem;

import java.util.List;

public record PurchaseOrderResponse(PurchaseOrder order, List<PurchaseOrderItem> items) {
}
