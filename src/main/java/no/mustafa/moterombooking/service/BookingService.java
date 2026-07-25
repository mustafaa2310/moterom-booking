package no.mustafa.moterombooking.service;

import no.mustafa.moterombooking.domain.Booking;
import no.mustafa.moterombooking.domain.BookingStatus;
import no.mustafa.moterombooking.domain.Role;
import no.mustafa.moterombooking.domain.Room;
import no.mustafa.moterombooking.dto.booking.BookingRequest;
import no.mustafa.moterombooking.dto.booking.BookingResponse;
import no.mustafa.moterombooking.exception.AccessDeniedOnResourceException;
import no.mustafa.moterombooking.exception.BookingConflictException;
import no.mustafa.moterombooking.exception.ResourceNotFoundException;
import no.mustafa.moterombooking.repository.BookingRepository;
import no.mustafa.moterombooking.repository.UserRepository;
import no.mustafa.moterombooking.security.AppUserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class BookingService {

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final RoomService roomService;

    public BookingService(BookingRepository bookingRepository, UserRepository userRepository, RoomService roomService) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.roomService = roomService;
    }

    @Transactional
    public BookingResponse createBooking(AppUserDetails currentUser, BookingRequest request) {
        if (!request.endTime().isAfter(request.startTime())) {
            throw new IllegalArgumentException("endTime must be after startTime");
        }
        if (request.startTime().isBefore(OffsetDateTime.now())) {
            throw new IllegalArgumentException("startTime must be in the future");
        }

        Room room = roomService.findRoomOrThrow(request.roomId());

        boolean overlaps = bookingRepository.existsOverlapping(
                room.getId(), request.startTime(), request.endTime(), BookingStatus.CONFIRMED);
        if (overlaps) {
            throw new BookingConflictException(
                    "Room '" + room.getName() + "' is already booked for part of the requested time range");
        }

        // Reference, not a fresh SELECT: the row is guaranteed to exist because
        // it's the currently authenticated user.
        var userRef = userRepository.getReferenceById(currentUser.getId());

        Booking booking = new Booking(room, userRef, request.title(), request.startTime(), request.endTime());
        bookingRepository.save(booking);
        return BookingResponse.from(booking);
    }

    public List<BookingResponse> listMyBookings(AppUserDetails currentUser) {
        return bookingRepository.findByUserIdOrderByStartTimeDesc(currentUser.getId()).stream()
                .map(BookingResponse::from)
                .toList();
    }

    public List<BookingResponse> listRoomBookings(UUID roomId) {
        roomService.findRoomOrThrow(roomId);
        return bookingRepository.findByRoomIdOrderByStartTimeDesc(roomId).stream()
                .map(BookingResponse::from)
                .toList();
    }

    @Transactional
    public void cancelBooking(AppUserDetails currentUser, UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("No booking with id " + bookingId));

        boolean isOwner = booking.getUser().getId().equals(currentUser.getId());
        boolean isAdmin = currentUser.getUser().getRole() == Role.ADMIN;
        if (!isOwner && !isAdmin) {
            throw new AccessDeniedOnResourceException("You may only cancel your own bookings");
        }

        booking.cancel();
    }
}
