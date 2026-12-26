package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.OrderStatus;
import org.iqmalr.hms.constant.PractitionerType;
import org.iqmalr.hms.constant.ServiceCategory;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.Practitioner;
import org.iqmalr.hms.entity.ServiceOrder;
import org.iqmalr.hms.entity.SurgeryBooking;
import org.iqmalr.hms.entity.Theatre;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.SurgeryBookingRequest;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.PractitionerRepository;
import org.iqmalr.hms.repository.ServiceOrderRepository;
import org.iqmalr.hms.repository.SurgeryBookingRepository;
import org.iqmalr.hms.repository.TheatreRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.SurgeryService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SurgeryServiceImpl implements SurgeryService {
    private final TheatreRepository theatres;
    private final SurgeryBookingRepository bookings;
    private final ServiceOrderRepository orders;
    private final EncounterRepository encounters;
    private final PractitionerRepository practitioners;

    @Override
    @Transactional
    public Theatre createTheatre(String name) {
        Theatre theatre = new Theatre();
        theatre.setName(name.trim());
        return theatres.saveAndFlush(theatre);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Theatre> listTheatres() {
        return theatres.findAllByOrderByName();
    }

    @Override
    @Transactional
    public SurgeryBooking book(UUID orderId, SurgeryBookingRequest request) {
        UUID encounterId = orders.findEncounterIdById(orderId).orElseThrow(() -> ApiException.notFound("Service order"));
        Encounter encounter = encounters.lockById(encounterId).orElseThrow(() -> ApiException.notFound("Encounter"));
        ServiceOrder order = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Service order"));
        if (order.getCategory() != ServiceCategory.SURGERY) {
            throw ApiException.badRequest("Only a surgery order can be booked into a theatre");
        }
        if (order.getStatus() != OrderStatus.ORDERED || encounter.getStatus() == EncounterStatus.CANCELLED) {
            throw ApiException.conflict("This surgery can no longer be booked");
        }
        if (!request.endsAt().isAfter(request.startsAt())) {
            throw ApiException.badRequest("endsAt must be after startsAt");
        }
        if (!theatres.existsById(request.theatreId())) {
            throw ApiException.notFound("Theatre");
        }
        Practitioner surgeon = practitioners.findById(request.surgeonId()).orElseThrow(() -> ApiException.notFound("Practitioner"));
        if (surgeon.getType() != PractitionerType.DOCTOR) {
            throw ApiException.badRequest("The surgeon must be a doctor");
        }
        SurgeryBooking booking = bookings.findByOrderId(orderId).orElseGet(SurgeryBooking::new);
        booking.setOrderId(orderId);
        booking.setTheatreId(request.theatreId());
        booking.setSurgeonId(request.surgeonId());
        booking.setStartsAt(request.startsAt());
        booking.setEndsAt(request.endsAt());
        return bookings.saveAndFlush(booking);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurgeryBooking> schedule(LocalDate date) {
        LocalDate day = date == null ? Current.today() : date;
        return bookings.findByStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAt(
                day.atStartOfDay(Current.ZONE).toInstant(), day.plusDays(1).atStartOfDay(Current.ZONE).toInstant());
    }

    @Override
    @EventListener
    @Transactional
    public void onEncounterStatusChanged(EncounterStatusChanged event) {
        if (event.to() == EncounterStatus.CANCELLED) {
            bookings.deletePendingByEncounterId(event.encounter().getId());
        }
    }
}
