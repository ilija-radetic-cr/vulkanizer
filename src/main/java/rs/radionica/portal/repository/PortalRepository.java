package rs.radionica.portal.repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface PortalRepository {
    @SqlQuery("""
                SELECT a.customer_id,a.username,a.password_hash,a.access_version
                FROM customer_account a JOIN customer c ON c.id=a.customer_id
                WHERE a.username=:username AND a.active AND c.active
                """)
    List<Map<String, Object>> account(@Bind("username") String username);

    @SqlQuery("""
                SELECT count(*) FROM customer_account a JOIN customer c ON c.id=a.customer_id
                WHERE a.customer_id=:customerId AND a.access_version=:version AND a.active AND c.active
                """)
    long activeSession(@Bind("customerId") long customerId, @Bind("version") long version);

    @SqlQuery("SELECT username,active FROM customer_account WHERE customer_id=:customerId")
    List<Map<String, Object>> accountForCustomer(@Bind("customerId") long customerId);

    @SqlUpdate("""
                INSERT INTO customer_account(customer_id,username,password_hash) VALUES(:customerId,:username,:passwordHash)
                ON CONFLICT(customer_id) DO UPDATE SET username=excluded.username,
                    password_hash=excluded.password_hash,active=true,
                    access_version=customer_account.access_version+1
                """)
    void saveAccount(@Bind("customerId") long customerId, @Bind("username") String username, @Bind("passwordHash") String passwordHash);

    @SqlUpdate("UPDATE customer_account SET active=false,access_version=access_version+1 WHERE customer_id=:customerId AND active")
    int disableAccount(@Bind("customerId") long customerId);

    @SqlQuery("SELECT id,registration,description FROM vehicle WHERE customer_id=:customerId AND active ORDER BY registration")
    List<Map<String, Object>> vehicles(@Bind("customerId") long customerId);

    @SqlQuery("""
                SELECT s.id,s.label,s.quantity,s.season,s.state,s.vehicle_id,v.registration,p.due_date,
                       s.state='STORED' AND NOT EXISTS (SELECT 1 FROM active_set_reservation r WHERE r.set_id=s.id) AS bookable
                FROM tyre_set s LEFT JOIN vehicle v ON v.id=s.vehicle_id LEFT JOIN storage_period p ON p.set_id=s.id AND p.ended_at IS NULL
                WHERE s.customer_id=:customerId AND s.active ORDER BY s.label
                """)
    List<Map<String, Object>> sets(@Bind("customerId") long customerId);

    @SqlQuery("""
                SELECT id,description,starts_at,ends_at,status,version,
                       (portal_booking_key IS NOT NULL AND status='BOOKED' AND starts_at>now()) AS can_cancel
                FROM appointment WHERE customer_id=:customerId
                ORDER BY (status='BOOKED' AND starts_at>now()) DESC,
                         CASE WHEN status='BOOKED' AND starts_at>now() THEN starts_at END, starts_at DESC LIMIT 100
                """)
    List<Map<String, Object>> appointments(@Bind("customerId") long customerId);

    @SqlQuery("SELECT id,subject,status,arrived_at,handed_at FROM work_order WHERE customer_id=:customerId ORDER BY id DESC LIMIT 100")
    List<Map<String, Object>> orders(@Bind("customerId") long customerId);

    @SqlQuery("SELECT id,subject,status,arrived_at,handed_at,version FROM work_order WHERE customer_id=:customerId AND id=:orderId")
    Optional<Map<String, Object>> order(@Bind("customerId") long customerId, @Bind("orderId") long orderId);

    @SqlQuery("""
                SELECT i.description,i.unit,i.quantity,i.price,i.done
                FROM order_item i JOIN work_order w ON w.id=i.order_id
                WHERE w.customer_id=:customerId AND w.id=:orderId AND i.approval='APPROVED' ORDER BY i.id
                """)
    List<Map<String, Object>> orderItems(@Bind("customerId") long customerId, @Bind("orderId") long orderId);

    @SqlQuery("""
                SELECT b.bill_id,b.total,b.paid,b.due,w.bill_needs_revision FROM balance b
                JOIN work_order w ON w.id=b.order_id
                WHERE w.customer_id=:customerId AND w.id=:orderId
                """)
    Optional<Map<String, Object>> orderBalance(@Bind("customerId") long customerId, @Bind("orderId") long orderId);

    @SqlQuery("""
                SELECT i.id,i.description,i.unit,i.quantity,i.price
                FROM order_item i JOIN work_order w ON w.id=i.order_id
                WHERE w.customer_id=:customerId AND w.id=:orderId AND w.status NOT IN ('HANDED','CANCELLED','READY')
                  AND i.approval='PENDING' AND NOT i.done ORDER BY i.id
                """)
    List<Map<String, Object>> pendingItems(@Bind("customerId") long customerId, @Bind("orderId") long orderId);

    @SqlQuery("""
                SELECT r.id,r.preferred_start,r.description,r.status,r.note,r.created_at,
                       a.starts_at AS confirmed_start,a.status AS appointment_status
                FROM customer_booking_request r LEFT JOIN appointment a ON a.id=r.appointment_id
                WHERE r.customer_id=:customerId ORDER BY r.id DESC LIMIT 100
                """)
    List<Map<String, Object>> requests(@Bind("customerId") long customerId);

    @SqlQuery("SELECT count(*) FROM vehicle WHERE customer_id=:customerId AND id=:vehicleId AND active")
    long ownedVehicle(@Bind("customerId") long customerId, @Bind("vehicleId") long vehicleId);

    @SqlQuery("""
                SELECT vehicle_id FROM tyre_set WHERE customer_id=:customer AND id=:set AND active AND state='STORED'
                  AND NOT EXISTS (SELECT 1 FROM active_set_reservation r WHERE r.set_id=tyre_set.id)
                """)
    Optional<Map<String, Object>> bookableSet(@Bind("customer") long customer, @Bind("set") long set);

    @SqlQuery("SELECT id,customer_id,portal_booking_input FROM appointment WHERE portal_booking_key=:key")
    Optional<Map<String, Object>> bookingByKey(@Bind("key") UUID key);

    @SqlUpdate("UPDATE appointment SET portal_booking_key=:key,portal_booking_input=:input WHERE id=:appointment")
    void identifyBooking(@Bind("appointment") long appointment, @Bind("key") UUID key, @Bind("input") String input);

    @SqlQuery("""
                SELECT id FROM appointment WHERE customer_id=:customer AND id=:appointment AND portal_booking_key IS NOT NULL
                  AND status='BOOKED' AND starts_at>statement_timestamp() FOR UPDATE
                """)
    Optional<Long> requireUpcomingPortalBooking(@Bind("customer") long customer, @Bind("appointment") long appointment);

    @SqlQuery("""
                SELECT r.id,r.preferred_start,r.description,c.name,c.phone,c.email,v.registration,s.label
                FROM customer_booking_request r JOIN customer c ON c.id=r.customer_id
                LEFT JOIN vehicle v ON v.id=r.vehicle_id LEFT JOIN tyre_set s ON s.id=r.set_id
                WHERE r.status='PENDING' ORDER BY r.created_at,r.id
                """)
    List<Map<String, Object>> pendingRequests();

    @SqlQuery("SELECT * FROM customer_booking_request WHERE id=:id FOR UPDATE")
    Optional<Map<String, Object>> lockRequest(@Bind("id") long id);

    @SqlUpdate("UPDATE customer_booking_request SET status='ACCEPTED',appointment_id=:appointment,resolved_at=now() WHERE id=:id")
    void accept(@Bind("id") long id, @Bind("appointment") long appointment);

    @SqlUpdate("UPDATE customer_booking_request SET status='DECLINED',note=:note,resolved_at=now() WHERE id=:id")
    void decline(@Bind("id") long id, @Bind("note") String note);

    @SqlUpdate("UPDATE customer_booking_request SET status='CANCELLED',resolved_at=now() WHERE id=:id")
    void cancel(@Bind("id") long id);

}
