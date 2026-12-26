package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.SurgeryBooking;
import org.iqmalr.hms.entity.Theatre;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.model.request.SurgeryBookingRequest;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface SurgeryService {
    Theatre createTheatre(String name);

    List<Theatre> listTheatres();

    SurgeryBooking book(UUID orderId, SurgeryBookingRequest request);

    List<SurgeryBooking> schedule(LocalDate date);

    void onEncounterStatusChanged(EncounterStatusChanged event);
}
