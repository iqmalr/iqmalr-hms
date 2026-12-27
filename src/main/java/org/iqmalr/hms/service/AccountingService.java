package org.iqmalr.hms.service;

import org.iqmalr.hms.event.MoneyMoved;
import org.iqmalr.hms.model.request.JournalRequest;
import org.iqmalr.hms.model.response.AccountBalance;
import org.iqmalr.hms.model.response.JournalEntryResponse;

import java.time.LocalDate;
import java.util.List;

public interface AccountingService {
    void onMoneyMoved(MoneyMoved event);

    JournalEntryResponse post(JournalRequest request);

    List<JournalEntryResponse> journal(LocalDate from, LocalDate to);

    List<AccountBalance> trialBalance(LocalDate from, LocalDate to);
}
