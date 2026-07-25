package no.mustafa.moterombooking.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import no.mustafa.moterombooking.dto.booking.BookingRequest;
import no.mustafa.moterombooking.dto.booking.BookingResponse;
import no.mustafa.moterombooking.security.AppUserDetails;
import no.mustafa.moterombooking.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/bookings")
@Tag(name = "Bookings", description = "Create, list and cancel meeting room bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(@AuthenticationPrincipal AppUserDetails currentUser,
                                                           @Valid @RequestBody BookingRequest request) {
        BookingResponse response = bookingService.createBooking(currentUser, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/me")
    public List<BookingResponse> listMyBookings(@AuthenticationPrincipal AppUserDetails currentUser) {
        return bookingService.listMyBookings(currentUser);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelBooking(@AuthenticationPrincipal AppUserDetails currentUser, @PathVariable UUID id) {
        bookingService.cancelBooking(currentUser, id);
    }
}
