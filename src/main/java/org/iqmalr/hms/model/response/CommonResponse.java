package org.iqmalr.hms.model.response;

import lombok.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CommonResponse<T> {
    private Integer statusCode;
    private String message;
    private T data;

    public static <T> ResponseEntity<CommonResponse<T>> of(HttpStatus status, String message, T data) {
        return ResponseEntity.status(status).body(CommonResponse.<T>builder()
                .statusCode(status.value()).message(message).data(data).build());
    }
}
