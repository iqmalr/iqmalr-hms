package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.Addendum;
import org.iqmalr.hms.entity.ProgressNote;
import org.iqmalr.hms.model.request.ProgressNoteRequest;
import org.iqmalr.hms.entity.VitalSign;
import org.iqmalr.hms.model.request.NoteRequest;
import org.iqmalr.hms.model.response.NoteResponse;
import org.iqmalr.hms.model.request.VitalSignRequest;
import java.util.List;
import java.util.UUID;

public interface NoteService {
    VitalSign recordVitalSign(UUID encounterId, VitalSignRequest request);

    List<VitalSign> vitalSigns(UUID encounterId);

    ProgressNote addProgressNote(UUID encounterId, ProgressNoteRequest request);

    List<ProgressNote> progressNotes(UUID encounterId);

    NoteResponse saveDraft(UUID encounterId, NoteRequest request);

    NoteResponse sign(UUID encounterId);

    NoteResponse get(UUID encounterId);

    Addendum addAddendum(UUID encounterId, String text);

    List<NoteResponse> patientHistory(UUID patientId);
}
