package rs.radionica.storage.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface StorageRepository {
    @SqlQuery("SELECT pg_advisory_xact_lock(84125)")
    List<Map<String, Object>> lockStorage();

    @SqlQuery("""
                INSERT INTO tyre_set(customer_id,vehicle_id,label,quantity,season,rims,details)
                VALUES(:customer,:vehicle,:label,:quantity,:season,:rims,:details)
                 RETURNING id
                """)
    long insertSet(@Bind("customer") long customer, @Bind("vehicle") Long vehicle, @Bind("label") String label, @Bind("quantity") int quantity, @Bind("season") String season, @Bind("rims") boolean rims, @Bind("details") String details);

    @SqlQuery("SELECT * FROM tyre_set WHERE id=:set FOR UPDATE")
    Optional<Map<String, Object>> lockSet(@Bind("set") long set);

    @SqlQuery("SELECT count(*) FROM active_set_reservation WHERE set_id=:set")
    long countReservations(@Bind("set") long set);

    @SqlUpdate("UPDATE tyre_set SET active=:active,version=version+1 WHERE id=:set")
    void setActive(@Bind("active") boolean active, @Bind("set") long set);

    @SqlQuery("SELECT * FROM location WHERE id=:location AND active FOR UPDATE")
    Optional<Map<String, Object>> lockLocation(@Bind("location") long location);

    @SqlQuery("SELECT coalesce(sum(quantity),0) FROM set_location WHERE location_id=:location")
    long occupiedQuantity(@Bind("location") long location);

    @SqlQuery("SELECT request_input FROM movement WHERE request_key=:key")
    List<Map<String, Object>> findMovementByKey(@Bind("key") UUID key);

    @SqlQuery("SELECT locations FROM set_location_summary WHERE set_id=:set")
    List<Map<String, Object>> locationSummary(@Bind("set") long set);

    @SqlQuery("""
                SELECT s.*, c.name customer_name, v.registration, p.due_date FROM tyre_set s
                JOIN customer c ON c.id=s.customer_id
                LEFT JOIN vehicle v ON v.id=s.vehicle_id
                LEFT JOIN LATERAL (SELECT due_date FROM storage_period WHERE set_id=s.id ORDER BY id DESC LIMIT 1) p ON true
                WHERE s.id=:set
                """)
    Optional<Map<String, Object>> movementSnapshot(@Bind("set") long set);

    @SqlUpdate("""
                INSERT INTO movement(request_key, request_input, set_id, order_id, kind, from_location, to_location, note, actor, snapshot, locations)
                VALUES (cast(:key AS uuid), :submitted, :set, :order, :kind, :from, :to, :note, :actorName, :snapshot, :locations)
                """)
    void insertMovement(@Bind("key") UUID key, @Bind("submitted") String submitted, @Bind("set") long set, @Bind("order") long order, @Bind("kind") String kind, @Bind("from") Long from, @Bind("to") Long to, @Bind("note") String note, @Bind("actorName") String actorName, @Bind("snapshot") String snapshot, @Bind("locations") String locations);

    @SqlUpdate("INSERT INTO set_location(set_id,location_id,quantity) VALUES(:set,:locationId,:quantity)")
    int insertPlacement(@Bind("set") long set, @Bind("locationId") long locationId, @Bind("quantity") int quantity);

    @SqlQuery("""
                INSERT INTO order_item(order_id,description,unit,quantity,price,approval,done)
                VALUES(:order,:description,'period',1,:price,'APPROVED',true)
                 RETURNING id
                """)
    long insertStorageCharge(@Bind("order") long order, @Bind("description") String description, @Bind("price") BigDecimal price);

    @SqlUpdate("""
                INSERT INTO storage_period(set_id,due_date,condition,price,order_id,item_id)
                VALUES(:set,:due,:condition,:price,:order,:item)
                """)
    void insertPeriod(@Bind("set") long set, @Bind("due") LocalDate due, @Bind("condition") String condition, @Bind("price") BigDecimal price, @Bind("order") long order, @Bind("item") long item);

    @SqlUpdate("UPDATE tyre_set SET state='STORED',location_id=:location,version=version+1 WHERE id=:set")
    void markStored(@Bind("location") long location, @Bind("set") long set);

    @SqlUpdate("DELETE FROM set_location WHERE set_id=:set")
    void clearPlacements(@Bind("set") long set);

    @SqlUpdate("UPDATE tyre_set SET location_id=:location,version=version+1 WHERE id=:set")
    void updatePrimaryLocation(@Bind("location") long location, @Bind("set") long set);

    @SqlQuery("SELECT order_id FROM active_set_reservation WHERE set_id=:set")
    List<Map<String, Object>> reservations(@Bind("set") long set);

    @SqlUpdate("UPDATE storage_period SET ended_at=now() WHERE set_id=:set AND ended_at IS NULL")
    void closeActivePeriod(@Bind("set") long set);

    @SqlUpdate("UPDATE tyre_set SET state='OUT',location_id=NULL,version=version+1 WHERE id=:set")
    void markIssued(@Bind("set") long set);

    @SqlQuery("SELECT * FROM storage_period WHERE set_id=:set AND ended_at IS NULL")
    Optional<Map<String, Object>> activePeriod(@Bind("set") long set);

    @SqlUpdate("UPDATE storage_period SET ended_at=now() WHERE id=:periodId")
    void closePeriod(@Bind("periodId") Long periodId);

    @SqlUpdate("""
                INSERT INTO tyre_detail(set_id,position,brand,dimension,dot,tread,damage)
                VALUES(:set,:position,:brand,:dimension,:dot,:tread,:damage)
                ON CONFLICT(set_id,position) DO UPDATE
                SET brand=excluded.brand,dimension=excluded.dimension,dot=excluded.dot,tread=excluded.tread,damage=excluded.damage
                """)
    void saveTyreDetail(@Bind("set") long set, @Bind("position") int position, @Bind("brand") String brand, @Bind("dimension") String dimension, @Bind("dot") String dot, @Bind("tread") BigDecimal tread, @Bind("damage") String damage);

    @SqlQuery("SELECT quantity FROM tyre_set WHERE id=:set")
    long setQuantity(@Bind("set") long set);

}
