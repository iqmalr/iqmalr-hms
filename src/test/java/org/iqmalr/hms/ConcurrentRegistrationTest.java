package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConcurrentRegistrationTest extends ConcurrencyTestSupport {
    static final int QUOTA = 6;
    static final int ATTEMPTS = 15;

    @Test
    void queueNumbersAreUniqueAndGapFreeAndQuotaHolds() throws Exception {
        Clinic clinic = newClinic(QUOTA);
        List<Callable<Integer>> registrations = new ArrayList<>();
        for (int i = 0; i < ATTEMPTS; i++) {
            Object body = visitBody(clinic, newPatient(clinic));
            registrations.add(() -> statusOf(HttpMethod.POST, "/api/v1/encounters", clinic.registration(), body));
        }

        List<Integer> statuses = inParallel(registrations);

        assertEquals(QUOTA, count(statuses, 201), statuses.toString());
        assertEquals(ATTEMPTS - QUOTA, count(statuses, 409), statuses.toString());
        List<Integer> queueNumbers = jdbc.queryForList(
                "SELECT queue_number FROM t_encounter WHERE schedule_id = ?::uuid ORDER BY queue_number", Integer.class, clinic.scheduleId());
        assertEquals(IntStream.rangeClosed(1, QUOTA).boxed().toList(), queueNumbers);
        assertEquals(QUOTA, jdbc.queryForObject(
                "SELECT last_number FROM t_queue_counter WHERE department_id = ?::uuid", Integer.class, clinic.departmentId()));
    }

    @Test
    void samePatientRegisteredTwiceAtOnceGetsOneEncounter() throws Exception {
        Clinic clinic = newClinic(ATTEMPTS);
        Object body = visitBody(clinic, newPatient(clinic));
        List<Callable<Integer>> registrations = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            registrations.add(() -> statusOf(HttpMethod.POST, "/api/v1/encounters", clinic.registration(), body));
        }

        List<Integer> statuses = inParallel(registrations);

        assertEquals(1, count(statuses, 201), statuses.toString());
        assertEquals(4, count(statuses, 409), statuses.toString());
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM t_encounter WHERE schedule_id = ?::uuid", Integer.class, clinic.scheduleId()));
    }
}
