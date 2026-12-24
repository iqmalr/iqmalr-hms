package org.iqmalr.hms;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InpatientMasterDataTest extends ConcurrencyTestSupport {
    @Test
    void wardRoomAndBedAreScopedUniqueAndDeletedBottomUp() throws Exception {
        Clinic clinic = newClinic(5);
        Clinic other = newClinic(5);
        String ward = post(201, "/api/v1/wards", clinic.admin(), Map.of("name", "Melati")).path("id").asString();
        post(409, "/api/v1/wards", clinic.admin(), Map.of("name", "melati"));
        post(403, "/api/v1/wards", clinic.nurse(), Map.of("name", "Mawar"));

        Map<String, Object> roomBody = Map.of("wardId", ward, "name", "101", "careClass", "CLASS_1");
        String room = post(201, "/api/v1/rooms", clinic.admin(), roomBody).path("id").asString();
        post(409, "/api/v1/rooms", clinic.admin(), roomBody);
        post(404, "/api/v1/rooms", other.admin(), roomBody);

        Map<String, Object> bedBody = Map.of("roomId", room, "code", "A");
        String bed = post(201, "/api/v1/beds", clinic.admin(), bedBody).path("id").asString();
        post(409, "/api/v1/beds", clinic.admin(), bedBody);
        post(404, "/api/v1/beds", other.admin(), bedBody);

        assertEquals(1, get(200, "/api/v1/beds", clinic.nurse()).size());
        assertEquals(0, get(200, "/api/v1/wards", other.admin()).size());
        call(404, HttpMethod.DELETE, "/api/v1/beds/" + bed, other.admin(), null);

        call(409, HttpMethod.DELETE, "/api/v1/wards/" + ward, clinic.admin(), null);
        call(409, HttpMethod.DELETE, "/api/v1/rooms/" + room, clinic.admin(), null);
        call(200, HttpMethod.DELETE, "/api/v1/beds/" + bed, clinic.admin(), null);
        call(200, HttpMethod.DELETE, "/api/v1/rooms/" + room, clinic.admin(), null);
        call(200, HttpMethod.DELETE, "/api/v1/wards/" + ward, clinic.admin(), null);
        post(201, "/api/v1/wards", clinic.admin(), Map.of("name", "Melati"));
    }
}
