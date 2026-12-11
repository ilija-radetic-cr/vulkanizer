package rs.radionica.orders.repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;

public interface OrderViewRepository {
    @SqlQuery("""
                SELECT w.*,b.due
                FROM work_order w
                JOIN balance b ON b.order_id=w.id
                WHERE (NOT cast(:open AS boolean) OR w.status NOT IN ('HANDED','CANCELLED'))
                AND (w.subject ILIKE :pattern OR w.contact ILIKE :pattern OR w.id::text=:q)
                AND (cast(:mechanic AS text) IS NULL OR (w.dispatched AND w.status IN ('WAITING','WORKING','PAUSED','READY')
                    AND EXISTS (SELECT 1 FROM app_user u WHERE u.id=w.mechanic_id AND u.active AND u.username=:mechanic)))
                ORDER BY w.id DESC
                LIMIT 30 OFFSET :offset
                """)
    List<Map<String, Object>> searchOrders(@Bind("open") boolean open, @Bind("pattern") String pattern, @Bind("q") String q, @Bind("offset") int offset, @Bind("mechanic") String mechanic);

    @SqlQuery("SELECT * FROM draft WHERE user_id=:accountId ORDER BY updated_at DESC")
    List<Map<String, Object>> employeeDrafts(@Bind("accountId") long accountId);

    default Optional<Map<String, Object>> orderDetails(long id, boolean finance) {
        return finance ? orderDetailsWithFinance(id) : orderDetailsWithoutFinance(id);
    }

    @SqlQuery("SELECT w.*,b.bill_id,b.total,b.paid,b.due FROM work_order w JOIN balance b ON b.order_id=w.id WHERE w.id=:id")
    Optional<Map<String, Object>> orderDetailsWithFinance(@Bind("id") long id);

    @SqlQuery("SELECT w.*,b.bill_id FROM work_order w JOIN balance b ON b.order_id=w.id WHERE w.id=:id")
    Optional<Map<String, Object>> orderDetailsWithoutFinance(@Bind("id") long id);

    @SqlQuery("""
                SELECT s.*,v.registration,ls.locations, (SELECT string_agg(sl.location_id::text || ':' || sl.quantity::text, ',' ORDER BY sl.location_id) FROM set_location sl WHERE sl.set_id=s.id) allocation FROM tyre_set s LEFT JOIN vehicle v ON v.id=s.vehicle_id JOIN work_order w ON w.customer_id=s.customer_id LEFT JOIN set_location_summary ls ON ls.set_id=s.id
                WHERE w.id=:id AND s.active AND (cast(:mechanic AS text) IS NULL OR EXISTS
                    (SELECT 1 FROM appointment a WHERE a.id=w.appointment_id AND a.set_id=s.id)
                    OR EXISTS (SELECT 1 FROM movement m WHERE m.order_id=w.id AND m.set_id=s.id))
                ORDER BY s.label
                """)
    List<Map<String, Object>> customerSets(@Bind("id") long id, @Bind("mechanic") String mechanic);

    @SqlQuery("""
                SELECT a.bay_id,a.mechanic_id
                FROM work_order w
                JOIN appointment a ON a.id=w.appointment_id
                WHERE w.id=:id
                """)
    List<Map<String, Object>> plannedAssignment(@Bind("id") long id);

    @SqlQuery("SELECT u.display_name FROM work_order w JOIN app_user u ON u.id=w.mechanic_id WHERE w.id=:id")
    List<Map<String, Object>> assignedMechanic(@Bind("id") long id);

    @SqlQuery("""
                SELECT count(*)
                FROM work_order w
                JOIN app_user u ON u.id=w.mechanic_id
                WHERE w.dispatched
                AND w.id=:id
                AND u.username=:actorName
                AND u.active
                """)
    long countAssignedEmployee(@Bind("id") long id, @Bind("actorName") String actorName);

    @SqlQuery("SELECT * FROM planned_issue WHERE order_id=:id")
    List<Map<String, Object>> plannedIssue(@Bind("id") long id);

    @SqlQuery("SELECT * FROM order_item WHERE order_id=:id ORDER BY id")
    List<Map<String, Object>> orderItems(@Bind("id") long id);

    @SqlQuery("SELECT * FROM package ORDER BY name")
    List<Map<String, Object>> packages();

    @SqlQuery("SELECT * FROM bill WHERE order_id=:id ORDER BY revision DESC")
    List<Map<String, Object>> billHistory(@Bind("id") long id);

    @SqlQuery("SELECT * FROM payment WHERE order_id=:id ORDER BY id DESC")
    List<Map<String, Object>> payments(@Bind("id") long id);

    @SqlQuery("""
                SELECT m.*,s.label
                FROM movement m
                JOIN tyre_set s ON s.id=m.set_id
                WHERE m.order_id=:id
                ORDER BY m.id DESC
                """)
    List<Map<String, Object>> movements(@Bind("id") long id);

    @SqlQuery("""
                SELECT action, actor, created_at, CASE WHEN action='HANDED' AND NOT :finance THEN '' ELSE detail END AS detail
                FROM audit WHERE entity='order' AND entity_id=:id
                AND (:finance OR action NOT IN ('BILL','PAYMENT','VOID','REFUND'))
                ORDER BY id DESC LIMIT 100
                """)
    List<Map<String, Object>> history(@Bind("finance") boolean finance, @Bind("id") long id);

}
