package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EncounterAcceptanceTest extends ConcurrencyTestSupport {
    static final Map<String, Object> REASON = Map.of("reason", "Patient left");

    @Test
    void everyTransitionRejectsRolesOutsideItsList() throws Exception {
        Clinic clinic = newClinic(10);
        String encounterId = newEncounter(clinic);
        String base = "/api/v1/encounters/" + encounterId;

        for (String token : List.of(clinic.doctor(), clinic.pharmacist(), clinic.cashier(), clinic.admin())) {
            post(403, base + "/check-in", token, null);
        }
        for (String token : List.of(clinic.registration(), clinic.nurse(), clinic.pharmacist(), clinic.cashier(), clinic.admin())) {
            post(403, base + "/call", token, null);
        }
        for (String token : List.of(clinic.nurse(), clinic.doctor(), clinic.pharmacist(), clinic.cashier())) {
            post(403, base + "/cancel", token, REASON);
        }
        for (String token : List.of(clinic.registration(), clinic.nurse(), clinic.pharmacist(), clinic.cashier(), clinic.admin())) {
            post(403, base + "/note/sign", token, null);
        }
        for (String token : List.of(clinic.registration(), clinic.nurse(), clinic.doctor(), clinic.cashier(), clinic.admin())) {
            post(403, base + "/prescription/dispense", token, null);
        }
        Map<String, Object> payment = Map.of("amount", 1000, "method", "CASH");
        for (String token : List.of(clinic.registration(), clinic.nurse(), clinic.doctor(), clinic.pharmacist(), clinic.admin())) {
            post(403, "/api/v1/invoices/" + UUID.randomUUID() + "/payments", token, payment);
        }
        assertEquals("REGISTERED", stateOf(clinic, encounterId));

        post(200, base + "/check-in", clinic.registration(), null);
        assertEquals("WAITING", stateOf(clinic, encounterId));
        post(200, base + "/call", clinic.doctor(), null);
        post(200, base + "/cancel", clinic.admin(), REASON);
        assertEquals("CANCELLED", stateOf(clinic, encounterId));
    }

    @Test
    void illegalTransitionsReturn409AndLeaveTheStateUnchanged() throws Exception {
        Clinic clinic = newClinic(10);

        String registered = newEncounter(clinic);
        assertRefused(clinic, registered, "REGISTERED", "call", "prescription/dispense");

        String waiting = newEncounter(clinic);
        post(200, "/api/v1/encounters/" + waiting + "/check-in", clinic.nurse(), null);
        assertRefused(clinic, waiting, "WAITING", "check-in", "prescription/dispense");

        String consulting = encounterInConsultation(clinic);
        assertRefused(clinic, consulting, "IN_CONSULTATION", "check-in", "call", "prescription/dispense");

        String billing = encounterInBilling(clinic);
        assertRefused(clinic, billing, "BILLING", "check-in", "call", "cancel", "prescription/dispense");

        String pharmacy = encounterInPharmacy(clinic, stockedMedicine(clinic, 1000, 5), 1);
        assertRefused(clinic, pharmacy, "PHARMACY", "check-in", "call", "cancel");

        String completed = completedEncounter(clinic);
        assertRefused(clinic, completed, "COMPLETED", "check-in", "call", "cancel", "prescription/dispense");

        String cancelled = newEncounter(clinic);
        post(200, "/api/v1/encounters/" + cancelled + "/cancel", clinic.registration(), REASON);
        assertRefused(clinic, cancelled, "CANCELLED", "check-in", "call", "cancel", "prescription/dispense");
    }

    @Test
    void cancelIsAllowedBeforePharmacyAndNeedsAReason() throws Exception {
        Clinic clinic = newClinic(10);
        for (String stage : List.of("REGISTERED", "WAITING", "IN_CONSULTATION")) {
            String encounterId = newEncounter(clinic);
            String base = "/api/v1/encounters/" + encounterId;
            if (!stage.equals("REGISTERED")) {
                post(200, base + "/check-in", clinic.nurse(), null);
            }
            if (stage.equals("IN_CONSULTATION")) {
                post(200, base + "/call", clinic.doctor(), null);
            }
            post(400, base + "/cancel", clinic.registration(), Map.of("reason", ""));
            post(400, base + "/cancel", clinic.registration(), Map.of("reason", "   "));
            assertEquals(stage, stateOf(clinic, encounterId));
            post(200, base + "/cancel", clinic.registration(), REASON);
            assertEquals("CANCELLED", stateOf(clinic, encounterId));
        }
    }

    @Test
    void concurrentTransitionsOnOneEncounterLetExactlyOneSucceed() throws Exception {
        Clinic clinic = newClinic(10);
        String base = "/api/v1/encounters/" + newEncounter(clinic);
        List<Callable<Integer>> attempts = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            attempts.add(() -> statusOf(HttpMethod.POST, base + "/check-in", clinic.nurse(), null));
        }

        List<Integer> statuses = inParallel(attempts);

        assertEquals(1, count(statuses, 200), statuses.toString());
        assertEquals(5, count(statuses, 409), statuses.toString());
        assertEquals("WAITING", get(200, base, clinic.doctor()).path("status").asString());
        assertEquals(2, get(200, base + "/history", clinic.admin()).size());
    }

    @Test
    void queueNumberRestartsAtOneOnTheNextDay() throws Exception {
        Clinic clinic = newClinic(10);
        assertEquals(1, post(201, "/api/v1/encounters", clinic.registration(), visitBody(clinic, newPatient(clinic))).path("queueNumber").asInt());
        assertEquals(2, post(201, "/api/v1/encounters", clinic.registration(), visitBody(clinic, newPatient(clinic))).path("queueNumber").asInt());

        Map<String, Object> nextWeek = Map.of("patientId", newPatient(clinic), "scheduleId", clinic.scheduleId(),
                "visitDate", LocalDate.now(ZONE).plusDays(7).toString());

        assertEquals(1, post(201, "/api/v1/encounters", clinic.registration(), nextWeek).path("queueNumber").asInt());
    }

    @Test
    void aPatientHasOneActiveEncounterPerDepartmentAndDateUntilItIsCancelled() throws Exception {
        Clinic clinic = newClinic(10);
        Map<String, Object> visit = visitBody(clinic, newPatient(clinic));
        String first = post(201, "/api/v1/encounters", clinic.registration(), visit).path("id").asString();

        post(409, "/api/v1/encounters", clinic.registration(), visit);

        post(200, "/api/v1/encounters/" + first + "/cancel", clinic.registration(), REASON);
        post(201, "/api/v1/encounters", clinic.registration(), visit);
    }

    @Test
    void queueListsTheDaysEncountersInQueueOrder() throws Exception {
        Clinic clinic = newClinic(10);
        List<String> registered = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            registered.add(newEncounter(clinic));
        }

        List<String> queue = new ArrayList<>();
        get(200, "/api/v1/encounters/queue?departmentId=" + clinic.departmentId(), clinic.nurse())
                .forEach(encounter -> queue.add(encounter.path("id").asString()));

        assertEquals(registered, queue);
    }

    @Test
    void anotherFacilityCannotSeeOrChangeAnEncounter() throws Exception {
        Clinic clinicA = newClinic(10);
        Clinic clinicB = newClinic(10);
        String encounterId = newEncounter(clinicA);
        String base = "/api/v1/encounters/" + encounterId;

        get(404, base, clinicB.doctor());
        post(404, base + "/check-in", clinicB.nurse(), null);
        post(404, base + "/cancel", clinicB.registration(), REASON);
        get(404, base + "/history", clinicB.admin());
        assertEquals(0, get(200, "/api/v1/encounters/queue?departmentId=" + clinicA.departmentId(), clinicB.nurse()).size());
        post(404, "/api/v1/encounters", clinicB.registration(), Map.of("patientId", newPatient(clinicB),
                "scheduleId", clinicA.scheduleId(), "visitDate", LocalDate.now(ZONE).toString()));
        assertEquals("REGISTERED", stateOf(clinicA, encounterId));
    }

    private void assertRefused(Clinic clinic, String encounterId, String state, String... actions) throws Exception {
        assertEquals(state, stateOf(clinic, encounterId));
        for (String action : actions) {
            String token = switch (action) {
                case "check-in" -> clinic.nurse();
                case "call", "note/sign" -> clinic.doctor();
                case "cancel" -> clinic.registration();
                case "prescription/dispense" -> clinic.pharmacist();
                default -> throw new IllegalArgumentException(action);
            };
            Object body = action.equals("cancel") ? REASON : null;
            post(409, "/api/v1/encounters/" + encounterId + "/" + action, token, body);
            assertEquals(state, stateOf(clinic, encounterId), action);
        }
    }
}
