package rs.radionica.scheduling.repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.customizer.BindMethods;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;
import rs.radionica.scheduling.BookingDetails;

public interface ScheduleRepository {
    @SqlQuery("SELECT pg_advisory_xact_lock(84123)")
    List<Map<String, Object>> lockSchedule();

    @SqlQuery("""
                WITH shifts AS (
                  SELECT cast(:date AS date) + d AS day, h.opens, h.closes, make_interval(mins => cast(:minutes AS int)) AS duration
                  FROM generate_series(0,cast(:days AS int)-1) d JOIN hours h ON true
                  WHERE h.active AND h.weekday=extract(isodow FROM cast(:date AS date)+d)
                ), candidates AS (
                  SELECT start AT TIME ZONE 'Europe/Belgrade' AS starts_at,
                         (start + duration) AT TIME ZONE 'Europe/Belgrade' AS ends_at
                  FROM shifts CROSS JOIN LATERAL generate_series(day+opens, day+closes-duration, interval '15 minutes') start
                )
                SELECT DISTINCT ON (t.starts_at) t.starts_at,b.id AS bay_id,b.name AS bay_name,
                       u.id AS mechanic_id,u.display_name AS mechanic_name
                FROM candidates t CROSS JOIN LATERAL (
                  SELECT id,name FROM bay WHERE active AND cast(:bayRequired AS boolean)
                  UNION ALL SELECT NULL::bigint, 'Bez radnog mesta' WHERE NOT cast(:bayRequired AS boolean)
                ) b CROSS JOIN app_user u
                WHERE t.starts_at>statement_timestamp() AND u.active AND u.role IN ('OWNER','MECHANIC')
                  AND NOT EXISTS (SELECT 1 FROM appointment a WHERE a.status IN ('BOOKED','ARRIVED')
                      AND a.id IS DISTINCT FROM cast(:edit AS bigint) AND (a.bay_id=b.id OR a.mechanic_id=u.id OR a.vehicle_id=cast(:vehicle AS bigint))
                      AND a.starts_at<t.ends_at AND a.ends_at>t.starts_at)
                  AND NOT EXISTS (SELECT 1 FROM resource_block r WHERE (r.bay_id=b.id OR r.mechanic_id=u.id)
                      AND r.starts_at<t.ends_at AND r.ends_at>t.starts_at)
                ORDER BY t.starts_at,b.id,u.id LIMIT cast(:limit AS integer)
                """)
    List<Map<String, Object>> availableSlots(@Bind("date") LocalDate date, @Bind("days") int days, @Bind("minutes") int minutes, @Bind("edit") Long edit, @Bind("bayRequired") boolean bayRequired, @Bind("vehicle") Long vehicle, @Bind("limit") Integer limit);

    @SqlQuery("""
                SELECT a.id FROM appointment a JOIN tyre_set s ON s.id=a.set_id
                WHERE a.id=:appointment AND a.version=:version AND s.version=:setVersion AND a.status='BOOKED' AND s.state='STORED'
                  AND (cast(:reception AS boolean) OR a.mechanic_id=(SELECT id FROM app_user WHERE username=:actorName AND active))
                FOR UPDATE OF a,s
                """)
    Optional<Map<String, Object>> lockForPreparation(@Bind("appointment") long appointment, @Bind("version") int version, @Bind("setVersion") int setVersion, @Bind("reception") boolean reception, @Bind("actorName") String actorName);

    @SqlUpdate("""
                UPDATE appointment SET prepared_at=now(),prepared_by=:actorName,prepared_set_version=:setVersion
                WHERE id=:appointmentId AND (prepared_at IS NULL OR prepared_set_version IS DISTINCT FROM :setVersion)
                """)
    int markPrepared(@Bind("actorName") String actorName, @Bind("setVersion") int setVersion, @Bind("appointmentId") Long appointmentId);

    @SqlQuery("SELECT id,vehicle_id FROM tyre_set WHERE id=:setId AND customer_id=:customer AND state='STORED' AND active FOR UPDATE")
    Optional<Map<String, Object>> lockStoredSet(@Bind("setId") Long setId, @Bind("customer") long customer);

    @SqlQuery("""
                SELECT count(*) FROM active_set_reservation
                WHERE set_id=:setId AND appointment_id IS DISTINCT FROM cast(:id AS bigint)
                """)
    long countOtherReservations(@Bind("setId") Long setId, @Bind("id") Long id);

    @SqlQuery("SELECT id FROM bay WHERE id=:bay AND active")
    Optional<Long> requireBay(@Bind("bay") long bay);

    @SqlQuery("SELECT * FROM hours WHERE weekday=:weekday AND active")
    Optional<Map<String, Object>> openingHours(@Bind("weekday") int weekday);

    @SqlQuery("""
                SELECT count(*)
                FROM resource_block
                WHERE (bay_id=cast(:bay AS bigint) OR mechanic_id=:mechanic)
                AND starts_at<:to
                AND ends_at>:from
                """)
    long countOverlappingBlocks(@Bind("bay") Long bay, @Bind("mechanic") long mechanic, @Bind("to") OffsetDateTime to, @Bind("from") OffsetDateTime from);

    default boolean vehicleBusy(long vehicle, Long edit, OffsetDateTime from, OffsetDateTime to) {
        return countVehicleBusy(vehicle, edit, from, to) > 0;
    }

    @SqlQuery("""
                SELECT count(*) FROM appointment WHERE vehicle_id=:vehicle AND status IN ('BOOKED','ARRIVED')
                  AND id IS DISTINCT FROM cast(:edit AS bigint) AND starts_at<:to AND ends_at>:from
                """)
    long countVehicleBusy(@Bind("vehicle") long vehicle, @Bind("edit") Long edit, @Bind("from") OffsetDateTime from, @Bind("to") OffsetDateTime to);

    @SqlQuery("""
                INSERT INTO appointment(customer_id,vehicle_id,description,channel,starts_at,ends_at,bay_id,mechanic_id,set_id,note)
                VALUES(:booking.customer,:booking.vehicle,:booking.description,:booking.channel,:booking.from,:booking.to,:booking.bay,:booking.mechanic,:booking.setId,:booking.note)
                 RETURNING id
                """)
    long insertBooking(@BindMethods("booking") BookingDetails booking);

    @SqlQuery("SELECT * FROM appointment WHERE id=:id FOR UPDATE")
    Optional<Map<String, Object>> lockAppointment(@Bind("id") Long id);

    @SqlUpdate("""
                UPDATE appointment
                SET prepared_at=NULL,prepared_by=NULL,prepared_set_version=NULL,customer_id=:booking.customer,vehicle_id=:booking.vehicle,description=:booking.description,channel=:booking.channel,starts_at=:booking.from,ends_at=:booking.to,bay_id=:booking.bay,mechanic_id=:booking.mechanic,set_id=:booking.setId,note=:booking.note,version=version+1
                WHERE id=:id
                """)
    void reschedule(@BindMethods("booking") BookingDetails booking, @Bind("id") Long id);

    @SqlUpdate("UPDATE appointment SET status=:status,version=version+1 WHERE id=:id")
    void cancel(@Bind("status") String status, @Bind("id") long id);

    @SqlQuery("""
                SELECT count(*)
                FROM appointment
                WHERE status IN ('BOOKED','ARRIVED')
                AND (bay_id=cast(:bay as bigint) OR mechanic_id=cast(:mechanic as bigint))
                AND starts_at<:end
                AND ends_at>:start
                """)
    long countOverlappingBookings(@Bind("bay") Long bay, @Bind("mechanic") Long mechanic, @Bind("end") OffsetDateTime end, @Bind("start") OffsetDateTime start);

    @SqlQuery("""
                SELECT count(*) FROM work_order
                WHERE statement_timestamp() >= cast(:start AS timestamptz) AND statement_timestamp() < cast(:end AS timestamptz)
                  AND ((occupies_bay AND bay_id=:bay) OR (status='WORKING' AND mechanic_id=:mechanic))
                """)
    long countOccupiedResources(@Bind("start") OffsetDateTime start, @Bind("end") OffsetDateTime end, @Bind("bay") Long bay, @Bind("mechanic") Long mechanic);

    @SqlQuery("INSERT INTO resource_block(bay_id,mechanic_id,starts_at,ends_at,reason) VALUES(:bay,:mechanic,:start,:end,:reason) RETURNING id")
    long insertBlock(@Bind("bay") Long bay, @Bind("mechanic") Long mechanic, @Bind("start") OffsetDateTime start, @Bind("end") OffsetDateTime end, @Bind("reason") String reason);

}
