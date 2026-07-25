package no.mustafa.moterombooking.repository;

import no.mustafa.moterombooking.domain.Booking;
import no.mustafa.moterombooking.domain.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    List<Booking> findByUserIdOrderByStartTimeDesc(UUID userId);

    List<Booking> findByRoomIdOrderByStartTimeDesc(UUID roomId);

    /**
     * Two half-open intervals [start1, end1) and [start2, end2) overlap iff
     * start1 < end2 AND start2 < end1. Used as a fast pre-check before hitting
     * the database's exclusion constraint, so callers get a clean 409 instead
     * of a raw constraint-violation error in the common case.
     */
    @Query("""
            SELECT COUNT(b) > 0 FROM Booking b
            WHERE b.room.id = :roomId
              AND b.status = :status
              AND b.startTime < :end
              AND b.endTime > :start
            """)
    boolean existsOverlapping(@Param("roomId") UUID roomId,
                               @Param("start") OffsetDateTime start,
                               @Param("end") OffsetDateTime end,
                               @Param("status") BookingStatus status);
}
