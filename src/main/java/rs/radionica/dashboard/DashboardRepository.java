package rs.radionica.dashboard;

import java.util.List;
import java.util.Map;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;

public interface DashboardRepository {
    @SqlQuery("""
            SELECT w.*, b.due FROM work_order w JOIN balance b ON b.order_id=w.id
            LEFT JOIN appointment a ON a.id=w.appointment_id
            JOIN app_user u ON u.username=:actorName AND u.active
            WHERE w.dispatched AND NOT w.storage_only AND w.status IN ('WAITING','WORKING','PAUSED')
              AND (w.mechanic_id=u.id OR (w.mechanic_id IS NULL AND a.mechanic_id=u.id))
            ORDER BY w.priority DESC,w.arrived_at LIMIT 100
            """)
    List<Map<String, Object>> assignedOrders(@Bind("actorName") String actorName);

    @SqlQuery("""
            SELECT w.*,b.due FROM work_order w JOIN balance b ON b.order_id=w.id
            WHERE w.status='READY' AND w.bill_needs_revision
            ORDER BY w.priority DESC,w.arrived_at LIMIT 100
            """)
    List<Map<String, Object>> requiringRevision();

    @SqlQuery("""
            SELECT w.*,b.due FROM work_order w JOIN balance b ON b.order_id=w.id
            WHERE w.status NOT IN ('HANDED','CANCELLED') AND EXISTS
              (SELECT 1 FROM order_item i WHERE i.order_id=w.id AND i.approval='PENDING')
            ORDER BY w.priority DESC,w.arrived_at LIMIT 100
            """)
    List<Map<String, Object>> awaitingApproval();

    @SqlQuery("""
            SELECT w.*,b.due FROM work_order w JOIN balance b ON b.order_id=w.id
            WHERE w.status='READY' AND (NOT :owner OR NOT w.bill_needs_revision)
            ORDER BY w.priority DESC,w.arrived_at LIMIT 100
            """)
    List<Map<String, Object>> readyOrders(@Bind("owner") boolean owner);

    @SqlQuery("""
            SELECT w.id,w.subject,w.status,w.occupies_bay,u.display_name,b.name AS bay_name,
                   (SELECT detail FROM audit WHERE entity='order' AND entity_id=w.id
                    AND action='WORKING → PAUSED' ORDER BY id DESC LIMIT 1) AS pause_reason
            FROM work_order w JOIN app_user u ON u.id=w.mechanic_id
            LEFT JOIN bay b ON b.id=w.bay_id
            WHERE w.dispatched AND w.status IN ('WAITING','WORKING','PAUSED')
            ORDER BY w.occupies_bay DESC,w.priority DESC,w.arrived_at,w.id
            """)
    List<Map<String, Object>> shopFloor();

    @SqlQuery("""
            SELECT w.*,b.due FROM work_order w JOIN balance b ON b.order_id=w.id
            WHERE w.status='WAITING' AND NOT w.storage_only AND NOT w.dispatched
            ORDER BY w.priority DESC,w.arrived_at LIMIT 100
            """)
    List<Map<String, Object>> awaitingDispatch();

    @SqlQuery("""
            SELECT w.*,b.due FROM work_order w JOIN balance b ON b.order_id=w.id
            WHERE w.storage_only AND w.status='WAITING'
            ORDER BY w.priority DESC,w.arrived_at LIMIT 100
            """)
    List<Map<String, Object>> storageVisits();
}
