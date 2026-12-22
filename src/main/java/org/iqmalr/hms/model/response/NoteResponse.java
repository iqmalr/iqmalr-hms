package org.iqmalr.hms.model.response;

import org.iqmalr.hms.entity.Addendum;
import org.iqmalr.hms.entity.ClinicalNote;
import org.iqmalr.hms.entity.Diagnosis;
import org.iqmalr.hms.entity.Procedure;
import java.util.List;

public record NoteResponse(ClinicalNote note, List<Diagnosis> diagnoses, List<Procedure> procedures, List<Addendum> addenda) {
}
