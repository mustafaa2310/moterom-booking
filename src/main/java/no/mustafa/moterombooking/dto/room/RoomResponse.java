package no.mustafa.moterombooking.dto.room;

import no.mustafa.moterombooking.domain.Room;

import java.util.UUID;

public record RoomResponse(
        UUID id,
        String name,
        int capacity,
        String location
) {
    public static RoomResponse from(Room room) {
        return new RoomResponse(room.getId(), room.getName(), room.getCapacity(), room.getLocation());
    }
}
