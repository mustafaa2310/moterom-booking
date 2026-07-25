package no.mustafa.moterombooking.service;

import no.mustafa.moterombooking.domain.BookingStatus;
import no.mustafa.moterombooking.domain.Role;
import no.mustafa.moterombooking.domain.Room;
import no.mustafa.moterombooking.domain.User;
import no.mustafa.moterombooking.dto.booking.BookingRequest;
import no.mustafa.moterombooking.dto.booking.BookingResponse;
import no.mustafa.moterombooking.exception.AccessDeniedOnResourceException;
import no.mustafa.moterombooking.exception.BookingConflictException;
import no.mustafa.moterombooking.exception.ResourceNotFoundException;
import no.mustafa.moterombooking.repository.BookingRepository;
import no.mustafa.moterombooking.repository.UserRepository;
import no.mustafa.moterombooking.security.AppUserDetails;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for the application-level overlap check in BookingService.
 * The database also enforces this via an exclusion constraint (see V4 migration)
 * as a safety net against races, but that requires a real Postgres and is
 * covered separately by the Testcontainers-backed integration tests.
 */
@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RoomService roomService;

    @InjectMocks
    private BookingService bookingService;

    private Room room;
    private User user;
    private AppUserDetails currentUser;

    @BeforeEach
    void setUp() throws Exception {
        room = new Room("Kongen", 8, "3. etasje");
        setId(room, "id", UUID.randomUUID());

        user = new User("Ola Nordmann", "ola@example.com", "hashed", Role.USER);
        setId(user, "id", UUID.randomUUID());

        currentUser = new AppUserDetails(user);
    }

    private static void setId(Object target, String fieldName, UUID value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }

    @Test
    void createBooking_succeeds_whenNoOverlap() {
        OffsetDateTime start = OffsetDateTime.now().plusDays(1);
        OffsetDateTime end = start.plusHours(1);
        BookingRequest request = new BookingRequest(room.getId(), "Sprint planning", start, end);

        when(roomService.findRoomOrThrow(room.getId())).thenReturn(room);
        when(bookingRepository.existsOverlapping(room.getId(), start, end, BookingStatus.CONFIRMED))
                .thenReturn(false);
        when(userRepository.getReferenceById(user.getId())).thenReturn(user);

        BookingResponse response = bookingService.createBooking(currentUser, request);

        assertThat(response.roomId()).isEqualTo(room.getId());
        assertThat(response.userId()).isEqualTo(user.getId());
        assertThat(response.status()).isEqualTo("CONFIRMED");
        verify(bookingRepository).save(any());
    }

    @Test
    void createBooking_throwsConflict_whenOverlapExists() {
        OffsetDateTime start = OffsetDateTime.now().plusDays(1);
        OffsetDateTime end = start.plusHours(1);
        BookingRequest request = new BookingRequest(room.getId(), "Sprint planning", start, end);

        when(roomService.findRoomOrThrow(room.getId())).thenReturn(room);
        when(bookingRepository.existsOverlapping(room.getId(), start, end, BookingStatus.CONFIRMED))
                .thenReturn(true);

        assertThatThrownBy(() -> bookingService.createBooking(currentUser, request))
                .isInstanceOf(BookingConflictException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createBooking_throwsIllegalArgument_whenEndTimeNotAfterStartTime() {
        OffsetDateTime start = OffsetDateTime.now().plusDays(1);
        BookingRequest request = new BookingRequest(room.getId(), "Broken range", start, start);

        assertThatThrownBy(() -> bookingService.createBooking(currentUser, request))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(bookingRepository);
    }

    @Test
    void createBooking_throwsIllegalArgument_whenStartTimeInPast() {
        OffsetDateTime start = OffsetDateTime.now().minusHours(1);
        OffsetDateTime end = OffsetDateTime.now().plusHours(1);
        BookingRequest request = new BookingRequest(room.getId(), "Time travel", start, end);

        assertThatThrownBy(() -> bookingService.createBooking(currentUser, request))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(bookingRepository);
    }

    @Test
    void createBooking_propagatesNotFound_whenRoomMissing() {
        UUID missingRoomId = UUID.randomUUID();
        OffsetDateTime start = OffsetDateTime.now().plusDays(1);
        OffsetDateTime end = start.plusHours(1);
        BookingRequest request = new BookingRequest(missingRoomId, "Ghost room", start, end);

        when(roomService.findRoomOrThrow(missingRoomId))
                .thenThrow(new ResourceNotFoundException("No room with id " + missingRoomId));

        assertThatThrownBy(() -> bookingService.createBooking(currentUser, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cancelBooking_succeeds_whenCalledByOwner() throws Exception {
        var booking = new no.mustafa.moterombooking.domain.Booking(
                room, user, "Standup", OffsetDateTime.now().plusDays(1), OffsetDateTime.now().plusDays(1).plusHours(1));
        UUID bookingId = UUID.randomUUID();
        setId(booking, "id", bookingId);

        when(bookingRepository.findById(bookingId)).thenReturn(java.util.Optional.of(booking));

        bookingService.cancelBooking(currentUser, bookingId);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void cancelBooking_throwsAccessDenied_whenCalledByAnotherNonAdminUser() throws Exception {
        var booking = new no.mustafa.moterombooking.domain.Booking(
                room, user, "Standup", OffsetDateTime.now().plusDays(1), OffsetDateTime.now().plusDays(1).plusHours(1));
        UUID bookingId = UUID.randomUUID();
        setId(booking, "id", bookingId);

        User someoneElse = new User("Kari Nordmann", "kari@example.com", "hashed", Role.USER);
        setId(someoneElse, "id", UUID.randomUUID());
        AppUserDetails otherUser = new AppUserDetails(someoneElse);

        when(bookingRepository.findById(bookingId)).thenReturn(java.util.Optional.of(booking));

        assertThatThrownBy(() -> bookingService.cancelBooking(otherUser, bookingId))
                .isInstanceOf(AccessDeniedOnResourceException.class);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void cancelBooking_succeeds_whenCalledByAdmin_evenIfNotOwner() throws Exception {
        var booking = new no.mustafa.moterombooking.domain.Booking(
                room, user, "Standup", OffsetDateTime.now().plusDays(1), OffsetDateTime.now().plusDays(1).plusHours(1));
        UUID bookingId = UUID.randomUUID();
        setId(booking, "id", bookingId);

        User admin = new User("Admin Adminsen", "admin@example.com", "hashed", Role.ADMIN);
        setId(admin, "id", UUID.randomUUID());
        AppUserDetails adminUser = new AppUserDetails(admin);

        when(bookingRepository.findById(bookingId)).thenReturn(java.util.Optional.of(booking));

        bookingService.cancelBooking(adminUser, bookingId);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void cancelBooking_throwsNotFound_whenBookingMissing() {
        UUID missingId = UUID.randomUUID();
        when(bookingRepository.findById(missingId)).thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> bookingService.cancelBooking(currentUser, missingId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
