package rs.radionica.scheduling.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;

public interface ScheduleViewRepository {
    @SqlQuery("""
            SELECT r.*,b.name bay_name,u.display_name FROM resource_block r
            LEFT JOIN bay b ON b.id=r.bay_id LEFT JOIN app_user u ON u.id=r.mechanic_id
            WHERE r.ends_at>now() ORDER BY starts_at
            """)
    List<Map<String, Object>> resourceBlocks();

    @SqlQuery("""
            SELECT a.*, c.name customer_name,v.registration,b.name bay_name,u.display_name mechanic_name,s.label set_label,ls.locations location_name,
                   coalesce(a.prepared_at IS NOT NULL AND a.prepared_set_version=s.version,false) AS prepared
            FROM appointment a JOIN customer c ON c.id=a.customer_id LEFT JOIN vehicle v ON v.id=a.vehicle_id LEFT JOIN bay b ON b.id=a.bay_id
            JOIN app_user u ON u.id=a.mechanic_id LEFT JOIN tyre_set s ON s.id=a.set_id LEFT JOIN set_location_summary ls ON ls.set_id=s.id
            WHERE (a.starts_at AT TIME ZONE 'Europe/Belgrade')::date BETWEEN :from AND :to
              AND (NOT cast(:upcoming AS boolean) OR a.status='BOOKED')
              AND (cast(:mechanic AS text) IS NULL OR EXISTS (
                SELECT 1 FROM work_order w JOIN app_user assigned ON assigned.id=w.mechanic_id
                WHERE w.appointment_id=a.id AND w.dispatched AND assigned.active AND assigned.username=:mechanic
                  AND w.status IN ('WAITING','WORKING','PAUSED','READY')))
            ORDER BY a.starts_at,a.id LIMIT CASE WHEN :upcoming THEN 3 ELSE NULL END
            """)
    List<Map<String, Object>> appointments(@Bind("from") LocalDate from, @Bind("to") LocalDate to,
            @Bind("upcoming") boolean upcoming, @Bind("mechanic") String mechanic);

    @SqlQuery("""
            SELECT a.*, (extract(epoch FROM ends_at-starts_at)/60)::int AS minutes
            FROM appointment a WHERE id=:edit AND status='BOOKED'
            """)
    Optional<Map<String, Object>> booking(@Bind("edit") Long edit);

    @SqlQuery("""
            SELECT s.*,v.registration FROM tyre_set s LEFT JOIN vehicle v ON v.id=s.vehicle_id
            WHERE s.active AND s.state='STORED' AND NOT EXISTS (
              SELECT 1 FROM active_set_reservation r WHERE r.set_id=s.id AND r.appointment_id IS DISTINCT FROM cast(:edit AS bigint)
            ) ORDER BY label
            """)
    List<Map<String, Object>> availableSets(@Bind("edit") Long edit);

    @SqlQuery("""
            SELECT a.id,a.version,a.starts_at,s.version AS set_version,s.label,s.quantity,s.season,v.registration,ls.locations AS location,
                   a.prepared_by,a.prepared_at,coalesce(a.prepared_set_version=s.version,false) AS prepared,
                   u.username AS mechanic
            FROM appointment a JOIN tyre_set s ON s.id=a.set_id JOIN set_location_summary ls ON ls.set_id=s.id
            LEFT JOIN vehicle v ON v.id=coalesce(a.vehicle_id,s.vehicle_id)
            JOIN app_user u ON u.id=a.mechanic_id
            WHERE a.status='BOOKED' AND (a.starts_at AT TIME ZONE 'Europe/Belgrade')::date=:date
            AND (cast(:mechanic AS text) IS NULL OR u.username=:mechanic)
            ORDER BY a.starts_at,s.label
            """)
    List<Map<String, Object>> preparation(@Bind("date") LocalDate date, @Bind("mechanic") String mechanic);
}
