package org.iqmalr.hms.model.request;

import jakarta.validation.Valid;
import java.util.List;

public record NoteRequest(String subjective, String objective, String assessment, String plan,
                          @Valid List<DiagnosisRequest> diagnoses,
                          @Valid List<ProcedureRequest> procedures) {
}
