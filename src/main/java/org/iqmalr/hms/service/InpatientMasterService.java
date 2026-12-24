package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.Bed;
import org.iqmalr.hms.entity.Room;
import org.iqmalr.hms.entity.Ward;
import org.iqmalr.hms.model.request.BedRequest;
import org.iqmalr.hms.model.request.RoomRequest;
import org.iqmalr.hms.model.request.WardRequest;

import java.util.List;
import java.util.UUID;

public interface InpatientMasterService {
    List<Ward> listWards();

    Ward createWard(WardRequest request);

    Ward updateWard(UUID id, WardRequest request);

    void deleteWard(UUID id);

    List<Room> listRooms();

    Room createRoom(RoomRequest request);

    Room updateRoom(UUID id, RoomRequest request);

    void deleteRoom(UUID id);

    List<Bed> listBeds();

    Bed createBed(BedRequest request);

    Bed updateBed(UUID id, BedRequest request);

    void deleteBed(UUID id);
}
