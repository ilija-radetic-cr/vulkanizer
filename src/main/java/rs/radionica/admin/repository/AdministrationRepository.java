package rs.radionica.admin.repository;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface AdministrationRepository {
    @SqlQuery("INSERT INTO app_user(username,display_name,password_hash,role,active) VALUES(:username,:name,:passwordHash,:role,:active) RETURNING id")
    long createAccount(@Bind("username") String username, @Bind("name") String name, @Bind("passwordHash") String passwordHash, @Bind("role") String role, @Bind("active") boolean active);

    @SqlQuery("SELECT * FROM app_user WHERE id=:id FOR UPDATE")
    Optional<Map<String, Object>> lockAccount(@Bind("id") Long id);

    @SqlQuery("SELECT count(*) FROM app_user WHERE active AND role='OWNER' AND id<>:id")
    long countOtherActiveOwners(@Bind("id") Long id);

    @SqlQuery("SELECT count(*) FROM appointment WHERE mechanic_id=:id AND status='BOOKED' AND ends_at>now()")
    long countFutureBookings(@Bind("id") Long id);

    @SqlQuery("SELECT count(*) FROM work_order WHERE mechanic_id=:id AND status IN ('WAITING','WORKING','PAUSED')")
    long countAssignedWork(@Bind("id") Long id);

    @SqlUpdate("UPDATE app_user SET username=:username,display_name=:name,role=:role,active=:active WHERE id=:id")
    void updateAccount(@Bind("username") String username, @Bind("name") String name, @Bind("role") String role, @Bind("active") boolean active, @Bind("id") Long id);

    @SqlUpdate("UPDATE app_user SET password_hash=:passwordHash WHERE id=:id")
    void updatePassword(@Bind("passwordHash") String passwordHash, @Bind("id") Long id);

    @SqlQuery("INSERT INTO service(name,unit,price,minutes,per_unit,bay_required,active) VALUES(:name,:unit,:price,:minutes,:perUnit,:bayRequired,:active) RETURNING id")
    long createService(@Bind("name") String name, @Bind("unit") String unit, @Bind("price") BigDecimal price, @Bind("minutes") int minutes, @Bind("perUnit") boolean perUnit, @Bind("bayRequired") boolean bayRequired, @Bind("active") boolean active);

    @SqlUpdate("""
                UPDATE service
                SET name=:name,unit=:unit,price=:price,minutes=:minutes,per_unit=:perUnit,bay_required=:bayRequired,active=:active
                WHERE id=:id
                """)
    int updateService(@Bind("name") String name, @Bind("unit") String unit, @Bind("price") BigDecimal price, @Bind("minutes") int minutes, @Bind("perUnit") boolean perUnit, @Bind("bayRequired") boolean bayRequired, @Bind("active") boolean active, @Bind("id") Long id);

    @SqlQuery("INSERT INTO bay(name) VALUES(:name) RETURNING id")
    long createBay(@Bind("name") String name);

    @SqlQuery("INSERT INTO location(name,capacity) VALUES(:name,:capacity) RETURNING id")
    long createLocation(@Bind("name") String name, @Bind("capacity") int capacity);

    @SqlQuery("""
                SELECT l.id,l.name,l.capacity,l.active,coalesce(sum(sl.quantity),0) AS occupied
                FROM location l LEFT JOIN set_location sl ON sl.location_id=l.id
                GROUP BY l.id ORDER BY l.name
                """)
    List<Map<String, Object>> locations();

    @SqlQuery("SELECT * FROM location WHERE id=:id FOR UPDATE")
    Optional<Map<String, Object>> lockLocation(@Bind("id") long id);

    @SqlQuery("SELECT coalesce(sum(quantity),0) FROM set_location WHERE location_id=:id")
    long locationOccupancy(@Bind("id") long id);

    @SqlUpdate("UPDATE location SET name=:name,capacity=:capacity,active=:active WHERE id=:id")
    void updateLocation(@Bind("id") long id, @Bind("name") String name, @Bind("capacity") int capacity, @Bind("active") boolean active);

    @SqlQuery("""
                SELECT count(*)
                FROM appointment
                WHERE status='BOOKED'
                AND starts_at>now()
                AND extract(isodow
                FROM starts_at AT TIME ZONE 'Europe/Belgrade')=:weekday
                AND (NOT cast(:active as boolean) OR (starts_at AT TIME ZONE 'Europe/Belgrade')::time<cast(:opens as time) OR (ends_at AT TIME ZONE 'Europe/Belgrade')::time>cast(:closes as time))
                """)
    long countBookingsOutsideHours(@Bind("weekday") int weekday, @Bind("active") boolean active, @Bind("opens") LocalTime opens, @Bind("closes") LocalTime closes);

    @SqlUpdate("UPDATE hours SET opens=:opens,closes=:closes,active=:active WHERE weekday=:weekday")
    void updateHours(@Bind("opens") LocalTime opens, @Bind("closes") LocalTime closes, @Bind("active") boolean active, @Bind("weekday") int weekday);

    @SqlQuery("SELECT count(*) FROM service WHERE id=:service AND storage_tariff")
    long countStorageTariffs(@Bind("service") long service);

    @SqlQuery("INSERT INTO package(name) VALUES(:name) RETURNING id")
    long createPackage(@Bind("name") String name);

    @SqlUpdate("""
                INSERT INTO package_item(package_id,service_id,quantity)
                VALUES(:pack,:service,:quantity)
                ON CONFLICT(package_id,service_id) DO UPDATE
                SET quantity=excluded.quantity
                """)
    void savePackageItem(@Bind("pack") Long pack, @Bind("service") long service, @Bind("quantity") BigDecimal quantity);

    @SqlUpdate("DELETE FROM resource_block WHERE id=:id")
    void deleteBlock(@Bind("id") long id);

    @SqlQuery("SELECT id,username,display_name,role,active FROM app_user ORDER BY id")
    List<Map<String, Object>> accounts();

    @SqlQuery("SELECT * FROM hours ORDER BY weekday")
    List<Map<String, Object>> openingHours();

}
