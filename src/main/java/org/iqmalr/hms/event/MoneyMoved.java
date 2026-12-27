package org.iqmalr.hms.event;

import org.iqmalr.hms.constant.Account;
import org.iqmalr.hms.constant.JournalSource;

import java.util.UUID;

public record MoneyMoved(JournalSource source, UUID reference, Account debit, Account credit, long amount) {
}
