package rs.radionica.storage.repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;

public interface StorageViewRepository {
    @SqlQuery("""
                SELECT s.*,c.name customer_name,v.registration,ls.locations location_name,p.due_date
                FROM tyre_set s
                JOIN customer c ON c.id=s.customer_id
                LEFT
                JOIN set_location_summary ls ON ls.set_id=s.id
                LEFT
                JOIN storage_period p ON p.set_id=s.id
                AND p.ended_at IS NULL
                LEFT JOIN vehicle v ON v.id=s.vehicle_id
                WHERE s.active<>cast(:archived as boolean)
                AND (s.label ILIKE :pattern OR c.name ILIKE :pattern OR s.details ILIKE :pattern
                     OR regexp_replace(v.registration,'[[:space:]-]','','g') ILIKE regexp_replace(cast(:pattern AS text),'[[:space:]-]','','g'))
                AND (cast(:mechanic AS text) IS NULL OR EXISTS (
                    SELECT 1 FROM work_order w JOIN app_user u ON u.id=w.mechanic_id
                    LEFT JOIN appointment a ON a.id=w.appointment_id
                    WHERE u.username=:mechanic AND u.active AND w.dispatched
                      AND w.status IN ('WAITING','WORKING','PAUSED','READY')
                      AND (a.set_id=s.id OR EXISTS (SELECT 1 FROM movement m WHERE m.order_id=w.id AND m.set_id=s.id))
                ))
                ORDER BY s.id DESC
                LIMIT 30 OFFSET :offset
                """)
    List<Map<String, Object>> searchSets(@Bind("archived") boolean archived, @Bind("pattern") String pattern, @Bind("offset") int offset, @Bind("mechanic") String mechanic);

    @SqlQuery("""
                SELECT s.*,c.name customer_name,v.registration,ls.locations location_name
                FROM tyre_set s LEFT JOIN vehicle v ON v.id=s.vehicle_id
                JOIN customer c ON c.id=s.customer_id
                LEFT
                JOIN set_location_summary ls ON ls.set_id=s.id
                WHERE s.id=:id
                """)
    Optional<Map<String, Object>> setDetails(@Bind("id") long id);

    @SqlQuery("SELECT * FROM tyre_detail WHERE set_id=:id ORDER BY position")
    List<Map<String, Object>> tyreDetails(@Bind("id") long id);

    @SqlQuery("""
                SELECT p.*, EXISTS (SELECT 1 FROM seasonal_contact_opt_out opt WHERE opt.period_id=p.id) AS calling_stopped
                FROM storage_period p WHERE p.set_id=:id AND
                  (cast(:mechanic AS text) IS NULL OR EXISTS (
                    SELECT 1 FROM work_order w JOIN app_user u ON u.id=w.mechanic_id
                    WHERE w.id=p.order_id AND u.username=:mechanic AND u.active AND w.dispatched
                      AND w.status IN ('WAITING','WORKING','PAUSED','READY')))
                ORDER BY p.id DESC
                """)
    List<Map<String, Object>> periods(@Bind("id") long id, @Bind("mechanic") String mechanic);

    @SqlQuery("""
                SELECT m.* FROM movement m WHERE m.set_id=:id AND
                  (cast(:mechanic AS text) IS NULL OR EXISTS (
                    SELECT 1 FROM work_order w JOIN app_user u ON u.id=w.mechanic_id
                    WHERE w.id=m.order_id AND u.username=:mechanic AND u.active AND w.dispatched
                      AND w.status IN ('WAITING','WORKING','PAUSED','READY')))
                ORDER BY m.id DESC
                """)
    List<Map<String, Object>> movements(@Bind("id") long id, @Bind("mechanic") String mechanic);

}
