package no.mustafa.moterombooking.service;

import no.mustafa.moterombooking.domain.Room;
import no.mustafa.moterombooking.dto.room.RoomRequest;
import no.mustafa.moterombooking.dto.room.RoomResponse;
import no.mustafa.moterombooking.exception.ResourceNotFoundException;
import no.mustafa.moterombooking.repository.RoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class RoomService {

    private final RoomRepository roomRepository;

    public RoomService(RoomRepository roomRepository) {
        this.roomRepository = roomRepository;
    }

    public List<RoomResponse> listRooms() {
        return roomRepository.findAll().stream()
                .map(RoomResponse::from)
                .toList();
    }

    public RoomResponse getRoom(UUID id) {
        return RoomResponse.from(findRoomOrThrow(id));
    }

    @Transactional
    public RoomResponse createRoom(RoomRequest request) {
        if (roomRepository.existsByNameIgnoreCase(request.name())) {
            throw new IllegalArgumentException("A room named '" + request.name() + "' already exists");
        }
        Room room = new Room(request.name(), request.capacity(), request.location());
        roomRepository.save(room);
        return RoomResponse.from(room);
    }

    Room findRoomOrThrow(UUID id) {
        return roomRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No room with id " + id));
    }
}
