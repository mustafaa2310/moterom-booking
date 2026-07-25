package no.mustafa.moterombooking.dto.room;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record RoomRequest(
        @NotBlank(message = "must not be blank")
        String name,

        @Min(value = 1, message = "must be at least 1")
        int capacity,

        @NotBlank(message = "must not be blank")
        String location
) {
}
