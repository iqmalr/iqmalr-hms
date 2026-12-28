package org.iqmalr.hms.model.response;

import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.EncounterType;

import java.util.UUID;

public record VisitCount(UUID departmentId, String departmentName, EncounterType type, EncounterStatus status, long total) {
}
