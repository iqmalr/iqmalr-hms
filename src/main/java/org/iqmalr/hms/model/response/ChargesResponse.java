package org.iqmalr.hms.model.response;

import org.iqmalr.hms.entity.InvoiceItem;

import java.util.List;

public record ChargesResponse(List<InvoiceItem> items, long totalAmount, long depositAmount) {
}
