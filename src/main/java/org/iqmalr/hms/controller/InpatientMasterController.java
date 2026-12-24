package org.iqmalr.hms.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.Bed;
import org.iqmalr.hms.entity.Room;
import org.iqmalr.hms.entity.Ward;
import org.iqmalr.hms.model.request.BedRequest;
import org.iqmalr.hms.model.request.RoomRequest;
import org.iqmalr.hms.model.request.WardRequest;
import org.iqmalr.hms.model.response.CommonResponse;
import org.iqmalr.hms.service.InpatientMasterService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Inpatient master data")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class InpatientMasterController {
    private static final String CAN_WRITE = "hasRole('ADMIN')";

    private final InpatientMasterService master;

    @GetMapping("/wards")
    public ResponseEntity<CommonResponse<List<Ward>>> listWards() {
        return CommonResponse.of(HttpStatus.OK, "OK", master.listWards());
    }

    @PostMapping("/wards")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<Ward>> createWard(@Valid @RequestBody WardRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Ward created", master.createWard(request));
    }

    @PutMapping("/wards/{id}")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<Ward>> updateWard(@PathVariable UUID id, @Valid @RequestBody WardRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Ward updated", master.updateWard(id, request));
    }

    @DeleteMapping("/wards/{id}")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<Void>> deleteWard(@PathVariable UUID id) {
        master.deleteWard(id);
        return CommonResponse.of(HttpStatus.OK, "Ward deleted", null);
    }

    @GetMapping("/rooms")
    public ResponseEntity<CommonResponse<List<Room>>> listRooms() {
        return CommonResponse.of(HttpStatus.OK, "OK", master.listRooms());
    }

    @PostMapping("/rooms")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<Room>> createRoom(@Valid @RequestBody RoomRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Room created", master.createRoom(request));
    }

    @PutMapping("/rooms/{id}")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<Room>> updateRoom(@PathVariable UUID id, @Valid @RequestBody RoomRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Room updated", master.updateRoom(id, request));
    }

    @DeleteMapping("/rooms/{id}")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<Void>> deleteRoom(@PathVariable UUID id) {
        master.deleteRoom(id);
        return CommonResponse.of(HttpStatus.OK, "Room deleted", null);
    }

    @GetMapping("/beds")
    public ResponseEntity<CommonResponse<List<Bed>>> listBeds() {
        return CommonResponse.of(HttpStatus.OK, "OK", master.listBeds());
    }

    @PostMapping("/beds")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<Bed>> createBed(@Valid @RequestBody BedRequest request) {
        return CommonResponse.of(HttpStatus.CREATED, "Bed created", master.createBed(request));
    }

    @PutMapping("/beds/{id}")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<Bed>> updateBed(@PathVariable UUID id, @Valid @RequestBody BedRequest request) {
        return CommonResponse.of(HttpStatus.OK, "Bed updated", master.updateBed(id, request));
    }

    @DeleteMapping("/beds/{id}")
    @PreAuthorize(CAN_WRITE)
    public ResponseEntity<CommonResponse<Void>> deleteBed(@PathVariable UUID id) {
        master.deleteBed(id);
        return CommonResponse.of(HttpStatus.OK, "Bed deleted", null);
    }
}
