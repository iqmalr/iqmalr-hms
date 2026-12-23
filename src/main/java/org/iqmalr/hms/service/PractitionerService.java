package org.iqmalr.hms.service;

import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.Practitioner;
import org.iqmalr.hms.model.request.PractitionerRequest;

public interface PractitionerService {
    List<Practitioner> list();

    Practitioner create(PractitionerRequest request);

    Practitioner update(UUID id, PractitionerRequest request);

    void delete(UUID id);
}
