package no.mustafa.moterombooking.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import no.mustafa.moterombooking.dto.booking.BookingResponse;
import no.mustafa.moterombooking.dto.room.RoomRequest;
import no.mustafa.moterombooking.dto.room.RoomResponse;
import no.mustafa.moterombooking.service.BookingService;
import no.mustafa.moterombooking.service.RoomService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/rooms")
@Tag(name = "Rooms", description = "Meeting room management and availability")
public class RoomController {

    private final RoomService roomService;
    private final BookingService bookingService;

    public RoomController(RoomService roomService, BookingService bookingService) {
        this.roomService = roomService;
        this.bookingService = bookingService;
    }

    @GetMapping
    public List<RoomResponse> listRooms() {
        return roomService.listRooms();
    }

    @GetMapping("/{id}")
    public RoomResponse getRoom(@PathVariable UUID id) {
        return roomService.getRoom(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RoomResponse> createRoom(@Valid @RequestBody RoomRequest request) {
        RoomResponse response = roomService.createRoom(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}/bookings")
    public List<BookingResponse> listRoomBookings(@PathVariable UUID id) {
        return bookingService.listRoomBookings(id);
    }
}
