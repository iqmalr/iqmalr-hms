package org.iqmalr.hms.model.response;

import org.iqmalr.hms.constant.Account;

public record AccountBalance(Account account, long debit, long credit) {
}
