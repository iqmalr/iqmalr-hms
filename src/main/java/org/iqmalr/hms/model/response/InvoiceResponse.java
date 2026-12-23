package org.iqmalr.hms.model.response;

import org.iqmalr.hms.entity.Invoice;
import org.iqmalr.hms.entity.InvoiceItem;
import org.iqmalr.hms.entity.Payment;
import java.util.List;

public record InvoiceResponse(Invoice invoice, List<InvoiceItem> items, List<Payment> payments) {
}
