package org.iqmalr.hms.model.response;

import org.iqmalr.hms.constant.PaymentMethod;
import org.iqmalr.hms.entity.Payment;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record DailySummary(LocalDate date, Map<PaymentMethod, Long> totalByMethod, long total, List<Payment> voided) {
}
