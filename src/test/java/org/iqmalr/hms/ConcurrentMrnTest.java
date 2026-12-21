package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConcurrentMrnTest extends ConcurrencyTestSupport {
    static final int PATIENTS = 25;

    @Test
    void parallelRegistrationsGetUniqueMrns() throws Exception {
        Clinic clinic = newClinic(1);
        List<Callable<Integer>> registrations = new ArrayList<>();
        for (int i = 0; i < PATIENTS; i++) {
            Object body = patientBody();
            registrations.add(() -> statusOf(HttpMethod.POST, "/api/v1/patients", clinic.registration(), body));
        }

        List<Integer> statuses = inParallel(registrations);

        assertEquals(PATIENTS, count(statuses, 201), statuses.toString());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) - count(DISTINCT mrn) FROM m_patient", Integer.class));
        assertEquals(jdbc.queryForObject("SELECT count(*) FROM m_patient", Long.class),
                jdbc.queryForObject("SELECT last_value FROM m_mrn_counter WHERE id = 1", Long.class));
    }
}
