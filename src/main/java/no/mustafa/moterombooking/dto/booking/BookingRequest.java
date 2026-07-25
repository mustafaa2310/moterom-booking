package no.mustafa.moterombooking.dto.booking;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;
import java.util.UUID;

public record BookingRequest(
        @NotNull(message = "must not be null")
        UUID roomId,

        @NotBlank(message = "must not be blank")
        String title,

        @NotNull(message = "must not be null")
        OffsetDateTime startTime,

        @NotNull(message = "must not be null")
        OffsetDateTime endTime
) {
}
