package org.iqmalr.hms.model.response;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class AuthResponse {
    private String accessToken;
    private UUID facilityId;
    private List<FacilityOption> facilities;

    public record FacilityOption(UUID id, String name) {
    }
}
