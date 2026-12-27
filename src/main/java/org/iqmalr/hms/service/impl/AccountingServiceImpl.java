package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.Account;
import org.iqmalr.hms.constant.JournalSource;
import org.iqmalr.hms.entity.JournalEntry;
import org.iqmalr.hms.entity.JournalLine;
import org.iqmalr.hms.event.MoneyMoved;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.JournalRequest;
import org.iqmalr.hms.model.response.AccountBalance;
import org.iqmalr.hms.model.response.JournalEntryResponse;
import org.iqmalr.hms.repository.JournalEntryRepository;
import org.iqmalr.hms.repository.JournalLineRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.AccountingService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AccountingServiceImpl implements AccountingService {
    private final JournalEntryRepository entries;
    private final JournalLineRepository lines;

    @Override
    @EventListener
    @Transactional
    public void onMoneyMoved(MoneyMoved event) {
        if (event.amount() == 0) {
            return;
        }
        long amount = Math.abs(event.amount());
        Account debit = event.amount() > 0 ? event.debit() : event.credit();
        Account credit = event.amount() > 0 ? event.credit() : event.debit();
        save(Current.today(), event.source(), event.reference(), null, List.of(
                new JournalRequest.Line(debit, amount, 0), new JournalRequest.Line(credit, 0, amount)));
    }

    @Override
    @Transactional
    public JournalEntryResponse post(JournalRequest request) {
        long debit = 0;
        long credit = 0;
        for (JournalRequest.Line line : request.lines()) {
            if ((line.debit() == 0) == (line.credit() == 0)) {
                throw ApiException.badRequest("Each line needs either a debit or a credit");
            }
            debit = Math.addExact(debit, line.debit());
            credit = Math.addExact(credit, line.credit());
        }
        if (debit != credit) {
            throw ApiException.badRequest("The entry is not balanced");
        }
        return save(request.date(), JournalSource.MANUAL, null, request.description().trim(), request.lines());
    }

    @Override
    @Transactional(readOnly = true)
    public List<JournalEntryResponse> journal(LocalDate from, LocalDate to) {
        List<JournalEntry> found = entries.findByEntryDateBetweenOrderByCreatedAt(orToday(from), orToday(to));
        var byEntry = lines.findByEntryIdIn(found.stream().map(JournalEntry::getId).toList()).stream()
                .collect(Collectors.groupingBy(JournalLine::getEntryId));
        return found.stream()
                .map(entry -> new JournalEntryResponse(entry, byEntry.getOrDefault(entry.getId(), List.of())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccountBalance> trialBalance(LocalDate from, LocalDate to) {
        return lines.balances(orToday(from), orToday(to));
    }

    private JournalEntryResponse save(LocalDate date, JournalSource source, UUID reference, String description,
                                      List<JournalRequest.Line> requested) {
        JournalEntry entry = new JournalEntry();
        entry.setEntryDate(date);
        entry.setSource(source);
        entry.setReference(reference);
        entry.setDescription(description);
        entry.setPostedBy(Current.userId());
        entries.save(entry);
        return new JournalEntryResponse(entry, requested.stream().map(line -> {
            JournalLine saved = new JournalLine();
            saved.setEntryId(entry.getId());
            saved.setAccount(line.account());
            saved.setDebit(line.debit());
            saved.setCredit(line.credit());
            return lines.save(saved);
        }).toList());
    }

    private static LocalDate orToday(LocalDate date) {
        return date == null ? Current.today() : date;
    }
}
