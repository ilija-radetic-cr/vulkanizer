package rs.radionica.shared.repository;

import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;

public interface WorkAccessRepository {
    @SqlQuery("""
            SELECT count(*) FROM work_order w JOIN app_user u ON u.id = w.mechanic_id
            WHERE w.id = :orderId AND u.username = :username AND u.active AND w.dispatched
              AND w.status IN ('WAITING', 'WORKING', 'PAUSED', 'READY')
            """)
    long assignedOrder(@Bind("orderId") long orderId, @Bind("username") String username);

    @SqlQuery("""
            SELECT count(*) FROM work_order w JOIN app_user u ON u.id = w.mechanic_id
            LEFT JOIN appointment a ON a.id = w.appointment_id
            WHERE u.username = :username AND u.active AND w.dispatched
              AND w.status IN ('WAITING', 'WORKING', 'PAUSED', 'READY')
              AND (a.set_id = :setId OR EXISTS
                   (SELECT 1 FROM movement m WHERE m.order_id = w.id AND m.set_id = :setId))
            """)
    long assignedSet(@Bind("setId") long setId, @Bind("username") String username);
}
