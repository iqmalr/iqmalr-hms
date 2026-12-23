package org.iqmalr.hms.service;

import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.Facility;
import org.iqmalr.hms.model.request.FacilityRequest;

public interface FacilityService {
    List<Facility> list();

    Facility create(FacilityRequest request);

    Facility update(UUID id, FacilityRequest request);
}
