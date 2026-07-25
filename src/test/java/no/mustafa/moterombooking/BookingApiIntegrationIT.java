package no.mustafa.moterombooking;

import com.fasterxml.jackson.databind.ObjectMapper;
import no.mustafa.moterombooking.domain.Role;
import no.mustafa.moterombooking.domain.User;
import no.mustafa.moterombooking.dto.auth.AuthResponse;
import no.mustafa.moterombooking.dto.auth.LoginRequest;
import no.mustafa.moterombooking.dto.auth.RegisterRequest;
import no.mustafa.moterombooking.dto.booking.BookingRequest;
import no.mustafa.moterombooking.dto.booking.BookingResponse;
import no.mustafa.moterombooking.dto.room.RoomRequest;
import no.mustafa.moterombooking.dto.room.RoomResponse;
import no.mustafa.moterombooking.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end test against a real Postgres (via Testcontainers), exercising the
 * full stack: HTTP -> Spring Security/JWT -> service layer -> JPA -> the V4
 * migration's exclusion constraint. This is what actually proves double-booking
 * is impossible, not just that the application-level check fires.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BookingApiIntegrationIT {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private String userToken;
    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        String suffix = UUID.randomUUID().toString();

        String userEmail = "user-" + suffix + "@example.com";
        MvcResult registerResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Test User", userEmail, "password123"))))
                .andExpect(status().isCreated())
                .andReturn();
        userToken = readAuthResponse(registerResult).token();

        String adminEmail = "admin-" + suffix + "@example.com";
        User admin = new User("Admin", adminEmail, passwordEncoder.encode("password123"), Role.ADMIN);
        userRepository.saveAndFlush(admin);
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest(adminEmail, "password123"))))
                .andExpect(status().isOk())
                .andReturn();
        adminToken = readAuthResponse(loginResult).token();
    }

    @Test
    void unauthenticatedRequest_isRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/bookings/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nonAdmin_cannotCreateRoom() throws Exception {
        var roomJson = objectMapper.writeValueAsString(new RoomRequest("Should Fail", 4, "1. etasje"));

        mockMvc.perform(post("/api/rooms")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(roomJson))
                .andExpect(status().isForbidden());
    }

    @Test
    void bookingFlow_preventsOverlap_allowsBackToBack_andFreesSlotOnCancel() throws Exception {
        String roomName = "Room-" + UUID.randomUUID();
        MvcResult roomResult = mockMvc.perform(post("/api/rooms")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RoomRequest(roomName, 6, "2. etasje"))))
                .andExpect(status().isCreated())
                .andReturn();
        RoomResponse room = objectMapper.readValue(roomResult.getResponse().getContentAsString(), RoomResponse.class);

        OffsetDateTime start = OffsetDateTime.now().plusDays(1).withNano(0);
        OffsetDateTime end = start.plusHours(1);
        var firstBookingJson = objectMapper.writeValueAsString(
                new BookingRequest(room.id(), "Standup", start, end));

        MvcResult firstBookingResult = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBookingJson))
                .andExpect(status().isCreated())
                .andReturn();
        BookingResponse firstBooking = objectMapper.readValue(
                firstBookingResult.getResponse().getContentAsString(), BookingResponse.class);

        // Overlapping booking (starts halfway through the first one) must be rejected with 409
        var overlappingJson = objectMapper.writeValueAsString(new BookingRequest(
                room.id(), "Overlap attempt", start.plusMinutes(30), end.plusMinutes(30)));
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overlappingJson))
                .andExpect(status().isConflict());

        // A booking starting exactly when the first one ends does not overlap and succeeds
        var backToBackJson = objectMapper.writeValueAsString(
                new BookingRequest(room.id(), "Back to back", end, end.plusHours(1)));
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(backToBackJson))
                .andExpect(status().isCreated());

        // A user who doesn't own the booking (and isn't admin) cannot cancel it
        MvcResult otherUserRegister = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(
                                "Other User", "other-" + UUID.randomUUID() + "@example.com", "password123"))))
                .andExpect(status().isCreated())
                .andReturn();
        String otherUserToken = readAuthResponse(otherUserRegister).token();

        mockMvc.perform(delete("/api/bookings/{id}", firstBooking.id())
                        .header("Authorization", "Bearer " + otherUserToken))
                .andExpect(status().isForbidden());

        // The owner can cancel their own booking
        mockMvc.perform(delete("/api/bookings/{id}", firstBooking.id())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNoContent());

        // Once cancelled, the same time slot is bookable again
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBookingJson))
                .andExpect(status().isCreated());
    }

    private AuthResponse readAuthResponse(MvcResult result) throws Exception {
        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
    }
}
