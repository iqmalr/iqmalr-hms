package org.iqmalr.hms.model.response;

import org.iqmalr.hms.entity.JournalEntry;
import org.iqmalr.hms.entity.JournalLine;

import java.util.List;

public record JournalEntryResponse(JournalEntry entry, List<JournalLine> lines) {
}
