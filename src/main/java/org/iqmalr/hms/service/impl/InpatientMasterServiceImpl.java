package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.entity.Bed;
import org.iqmalr.hms.entity.Room;
import org.iqmalr.hms.entity.Ward;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.BedRequest;
import org.iqmalr.hms.model.request.RoomRequest;
import org.iqmalr.hms.model.request.WardRequest;
import org.iqmalr.hms.repository.BedAssignmentRepository;
import org.iqmalr.hms.repository.BedRepository;
import org.iqmalr.hms.repository.RoomRepository;
import org.iqmalr.hms.repository.WardRepository;
import org.iqmalr.hms.service.InpatientMasterService;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InpatientMasterServiceImpl implements InpatientMasterService {
    private final WardRepository wards;
    private final RoomRepository rooms;
    private final BedRepository beds;
    private final BedAssignmentRepository assignments;

    @Override
    public List<Ward> listWards() {
        return wards.findAll();
    }

    @Override
    public Ward createWard(WardRequest request) {
        return wards.save(apply(new Ward(), request));
    }

    @Override
    public Ward updateWard(UUID id, WardRequest request) {
        return wards.save(apply(find(wards, id, "Ward"), request));
    }

    @Override
    public void deleteWard(UUID id) {
        Ward ward = find(wards, id, "Ward");
        if (rooms.existsByWardId(id)) {
            throw ApiException.conflict("The ward still has rooms");
        }
        wards.delete(ward);
    }

    @Override
    public List<Room> listRooms() {
        return rooms.findAll();
    }

    @Override
    public Room createRoom(RoomRequest request) {
        return rooms.save(apply(new Room(), request));
    }

    @Override
    public Room updateRoom(UUID id, RoomRequest request) {
        return rooms.save(apply(find(rooms, id, "Room"), request));
    }

    @Override
    public void deleteRoom(UUID id) {
        Room room = find(rooms, id, "Room");
        if (beds.existsByRoomId(id)) {
            throw ApiException.conflict("The room still has beds");
        }
        rooms.delete(room);
    }

    @Override
    public List<Bed> listBeds() {
        return beds.findAll();
    }

    @Override
    public Bed createBed(BedRequest request) {
        return beds.save(apply(new Bed(), request));
    }

    @Override
    public Bed updateBed(UUID id, BedRequest request) {
        return beds.save(apply(find(beds, id, "Bed"), request));
    }

    @Override
    @Transactional
    public void deleteBed(UUID id) {
        Bed bed = beds.lockById(id).orElseThrow(() -> ApiException.notFound("Bed"));
        if (assignments.existsByBedIdAndReleasedAtIsNull(id)) {
            throw ApiException.conflict("The bed is occupied");
        }
        beds.delete(bed);
    }

    private static <T> T find(JpaRepository<T, UUID> repository, UUID id, String what) {
        return repository.findById(id).orElseThrow(() -> ApiException.notFound(what));
    }

    private static Ward apply(Ward ward, WardRequest request) {
        ward.setName(request.name().trim());
        return ward;
    }

    private Room apply(Room room, RoomRequest request) {
        room.setWardId(find(wards, request.wardId(), "Ward").getId());
        room.setName(request.name().trim());
        room.setCareClass(request.careClass());
        if (request.dailyRate() != null) {
            room.setDailyRate(request.dailyRate());
        }
        return room;
    }

    private Bed apply(Bed bed, BedRequest request) {
        bed.setRoomId(find(rooms, request.roomId(), "Room").getId());
        bed.setCode(request.code().trim());
        bed.setSatusehatLocationId(request.satusehatLocationId());
        return bed;
    }
}
