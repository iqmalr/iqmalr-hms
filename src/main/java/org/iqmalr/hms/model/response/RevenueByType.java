package org.iqmalr.hms.model.response;

import org.iqmalr.hms.constant.InvoiceItemType;

public record RevenueByType(InvoiceItemType type, long items, long amount) {
}
