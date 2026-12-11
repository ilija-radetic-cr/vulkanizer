package rs.radionica.orders.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface OrderRepository {
    @SqlQuery("SELECT * FROM work_order WHERE id=:id FOR UPDATE")
    Optional<Map<String, Object>> lockOrder(@Bind("id") long id);

    @SqlQuery("SELECT * FROM work_order WHERE id=:id AND customer_id=:customerId FOR UPDATE")
    Optional<Map<String, Object>> lockCustomerOrder(@Bind("id") long id, @Bind("customerId") long customerId);

    @SqlUpdate("UPDATE work_order SET version=version+1 WHERE id=:id")
    void incrementVersion(@Bind("id") long id);

    @SqlQuery("SELECT count(*) FROM app_user WHERE id=:mechanicId AND username=:actorName AND active")
    long countAssignedAccount(@Bind("mechanicId") Long mechanicId, @Bind("actorName") String actorName);

    @SqlUpdate("UPDATE work_order SET mechanic_id=:mechanic,version=version+1 WHERE id=:id")
    void assignMechanic(@Bind("mechanic") long mechanic, @Bind("id") long id);

    @SqlUpdate("UPDATE work_order SET dispatched=true,version=version+1 WHERE id=:id")
    void dispatch(@Bind("id") long id);

    @SqlQuery("SELECT count(*) FROM order_item WHERE order_id=:id AND approval='APPROVED' AND NOT done")
    long countAgreedItems(@Bind("id") long id);

    @SqlQuery("""
                SELECT count(*) FROM bill b JOIN work_order w ON w.id = b.order_id
                WHERE b.order_id = :orderId AND NOT w.bill_needs_revision
                """)
    long countCurrentBills(@Bind("orderId") long orderId);

    @SqlQuery("""
                SELECT count(*) FROM order_item
                WHERE order_id = :orderId AND NOT done AND approval <> 'REJECTED'
                """)
    long countUnresolvedItems(@Bind("orderId") long orderId);

    @SqlQuery("SELECT pg_advisory_xact_lock(84124)")
    List<Map<String, Object>> lockCreation();

    @SqlQuery("SELECT id,request_input FROM work_order WHERE request_key=:key")
    List<Map<String, Object>> findByRequestKey(@Bind("key") UUID key);

    @SqlQuery("SELECT id FROM work_order WHERE appointment_id=:appointment")
    List<Map<String, Object>> findByAppointment(@Bind("appointment") Long appointment);

    @SqlUpdate("UPDATE appointment SET status='ARRIVED',version=version+1 WHERE id=:appointment")
    void markArrived(@Bind("appointment") Long appointment);

    @SqlQuery("SELECT * FROM vehicle WHERE id=:vehicle")
    Optional<Map<String, Object>> vehicle(@Bind("vehicle") Long vehicle);

    @SqlQuery("SELECT id FROM work_order WHERE id=:related AND status='HANDED'")
    Optional<Map<String, Object>> requireHandedOrder(@Bind("related") Long related);

    @SqlQuery("""
                INSERT INTO work_order(request_key,request_input,customer_id,vehicle_id,subject,contact,has_contact,appointment_id,related_id,note,mechanic_id,storage_only)
                VALUES(:key,:submitted,:customer,:vehicle,:subject,:contact,:hasContact,:appointment,:related,:note,:assignedMechanic,:storageOnly)
                 RETURNING id
                """)
    long insertOrder(@Bind("key") UUID key, @Bind("submitted") String submitted, @Bind("customer") Long customer, @Bind("vehicle") Long vehicle, @Bind("subject") String subject, @Bind("contact") String contact, @Bind("hasContact") boolean hasContact, @Bind("appointment") Long appointment, @Bind("related") Long related, @Bind("note") String note, @Bind("assignedMechanic") Long assignedMechanic, @Bind("storageOnly") boolean storageOnly);

    @SqlQuery("SELECT * FROM service WHERE id=:service AND active")
    Optional<Map<String, Object>> activeService(@Bind("service") long service);

    @SqlUpdate("""
                INSERT INTO order_item(order_id,service_id,description,unit,quantity,price,approval)
                VALUES(:id,:service,:name,:unit,:quantity,:price,:approval)
                """)
    void insertItem(@Bind("id") long id, @Bind("service") long service, @Bind("name") String name, @Bind("unit") String unit, @Bind("quantity") BigDecimal quantity, @Bind("price") BigDecimal price, @Bind("approval") String approval);

    @SqlQuery("""
                SELECT p.service_id, p.quantity, s.name, s.unit, s.price, s.active, s.storage_tariff,
                       EXISTS (SELECT 1 FROM order_item i WHERE i.order_id=:id AND i.service_id=s.id) AS present
                FROM package_item p JOIN service s ON s.id=p.service_id
                WHERE p.package_id=:pack ORDER BY s.id
                """)
    List<Map<String, Object>> packageItems(@Bind("id") long id, @Bind("pack") long pack);

    @SqlUpdate("""
                INSERT INTO order_item(order_id,service_id,description,unit,quantity,price,approval)
                VALUES(:id,:serviceId,:name,:unit,:quantity,:price,'APPROVED')
                """)
    void insertPackageItem(@Bind("id") long id, @Bind("serviceId") Long serviceId, @Bind("name") String name, @Bind("unit") String unit, @Bind("quantity") BigDecimal quantity, @Bind("price") BigDecimal price);

    @SqlQuery("SELECT * FROM order_item WHERE id=:item AND order_id=:id")
    Optional<Map<String, Object>> orderItem(@Bind("item") long item, @Bind("id") long id);

    @SqlUpdate("UPDATE order_item SET done=true WHERE id=:item")
    void markItemDone(@Bind("item") long item);

    default boolean itemRequiresBay(long item) {
        return itemRequiresBayCount(item) > 0;
    }

    @SqlQuery("""
                SELECT count(*) FROM order_item i LEFT JOIN service s ON s.id=i.service_id
                WHERE i.id=:item AND coalesce(s.bay_required,true)
                """)
    long itemRequiresBayCount(@Bind("item") long item);

    @SqlUpdate("UPDATE order_item SET approval=:decision WHERE id=:item")
    void decideItem(@Bind("decision") String decision, @Bind("item") long item);

    @SqlUpdate("DELETE FROM order_item WHERE id=:item")
    void removeItem(@Bind("item") long item);

    @SqlQuery("SELECT count(*) FROM bill WHERE order_id=:id")
    long countBills(@Bind("id") long id);

    @SqlUpdate("UPDATE work_order SET bill_needs_revision=true WHERE id=:id")
    void markBillForRevision(@Bind("id") long id);

    @SqlQuery("""
                SELECT count(*) FROM resource_block WHERE (bay_id=cast(:bay AS bigint) OR mechanic_id=:mechanic)
                AND starts_at <= statement_timestamp() AND ends_at > statement_timestamp()
                """)
    long countActiveBlocks(@Bind("bay") Long bay, @Bind("mechanic") Long mechanic);

    @SqlQuery("""
                SELECT count(*) FROM appointment
                WHERE status IN ('BOOKED','ARRIVED')
                  AND id IS DISTINCT FROM cast(:appointmentId AS bigint)
                  AND NOT EXISTS (SELECT 1 FROM work_order finished
                                  WHERE finished.appointment_id=appointment.id
                                    AND finished.status IN ('HANDED','CANCELLED'))
                  AND (bay_id=cast(:bay AS bigint) OR mechanic_id=:mechanic)
                  AND starts_at <= statement_timestamp() AND ends_at > statement_timestamp()
                """)
    long countConflictingBookings(@Bind("appointmentId") Long appointmentId, @Bind("bay") Long bay, @Bind("mechanic") Long mechanic);

    @SqlUpdate("UPDATE work_order SET bay_id=:bay, mechanic_id=:mechanic, occupies_bay=(cast(:bay AS bigint) IS NOT NULL) WHERE id=:id")
    void occupyBay(@Bind("bay") Long bay, @Bind("mechanic") Long mechanic, @Bind("id") long id);

    @SqlQuery("""
                SELECT count(*) FROM order_item i LEFT JOIN service s ON s.id=i.service_id
                WHERE i.order_id=:id AND i.approval='APPROVED' AND NOT i.done AND i.product_id IS NULL
                  AND coalesce(s.bay_required,true)
                """)
    long countServicesRequiringBay(@Bind("id") long id);

    @SqlUpdate("INSERT INTO work_interval(order_id,mechanic_id) VALUES(:id,:mechanic)")
    void startInterval(@Bind("id") long id, @Bind("mechanic") Long mechanic);

    @SqlUpdate("UPDATE work_order SET occupies_bay=(:keepBay AND bay_id IS NOT NULL) WHERE id=:id")
    void setBayOccupancy(@Bind("keepBay") boolean keepBay, @Bind("id") long id);

    default boolean goodsOnly(long order) {
        return goodsOnlyCount(order) == 1;
    }

    @SqlQuery("""
                SELECT CASE WHEN count(*)>0 AND count(*) FILTER (WHERE product_id IS NULL)=0 THEN 1 ELSE 0 END
                FROM order_item WHERE order_id=:order
                """)
    long goodsOnlyCount(@Bind("order") long order);

    @SqlQuery("""
                SELECT (SELECT count(*) FROM order_item WHERE order_id=:id AND done)
                     + (SELECT count(*) FROM movement WHERE order_id=:id)
                """)
    long countWork(@Bind("id") long id);

    @SqlUpdate("UPDATE work_order SET occupies_bay=false WHERE id=:id")
    void releaseBay(@Bind("id") long id);

    @SqlQuery("SELECT count(*) FROM order_item WHERE order_id=:id AND done")
    long countCompletedItems(@Bind("id") long id);

    @SqlQuery("SELECT count(*) FROM movement WHERE order_id=:id")
    long countMovements(@Bind("id") long id);

    @SqlUpdate("UPDATE appointment SET status='CANCELLED',version=version+1 WHERE id=:appointment")
    void cancelAppointment(@Bind("appointment") long appointment);

    @SqlUpdate("UPDATE work_interval SET ended_at=now() WHERE order_id=:id AND ended_at IS NULL")
    int endInterval(@Bind("id") long id);

    @SqlUpdate("UPDATE work_order SET status=:next,version=version+1 WHERE id=:id")
    void changeStatus(@Bind("next") String next, @Bind("id") long id);

    @SqlUpdate("UPDATE work_order SET note=:note,priority=:priority,version=version+1 WHERE id=:id")
    void updateNote(@Bind("note") String note, @Bind("priority") int priority, @Bind("id") long id);

    @SqlQuery("SELECT count(*) FROM app_user WHERE username=:actorName AND role='MECHANIC'")
    long countMechanic(@Bind("actorName") String actorName);

}
