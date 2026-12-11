package rs.radionica.customers.repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface CustomerRepository {
    @SqlQuery("INSERT INTO customer(name,phone,email,note) VALUES(:name,:phone,:email,:note) RETURNING id")
    long insertCustomer(@Bind("name") String name, @Bind("phone") String phone,
            @Bind("email") String email, @Bind("note") String note);

    @SqlQuery("SELECT * FROM customer WHERE id=:id FOR UPDATE")
    Optional<Map<String, Object>> lockCustomer(@Bind("id") Long id);

    @SqlUpdate("UPDATE customer SET name=:name,phone=:phone,email=:email,note=:note WHERE id=:id")
    void updateCustomer(@Bind("name") String name, @Bind("phone") String phone, @Bind("email") String email,
            @Bind("note") String note, @Bind("id") Long id);

    @SqlQuery("SELECT id FROM customer WHERE id=:customer AND active")
    Optional<Long> requireActiveCustomer(@Bind("customer") long customer);

    @SqlQuery("INSERT INTO vehicle(customer_id,registration,description) VALUES(:customer,:registration,:description) RETURNING id")
    long insertVehicle(@Bind("customer") long customer, @Bind("registration") String registration,
            @Bind("description") String description);

    @SqlQuery("SELECT * FROM vehicle WHERE id=:id FOR UPDATE")
    Optional<Map<String, Object>> lockVehicle(@Bind("id") Long id);

    @SqlUpdate("UPDATE vehicle SET customer_id=:customer,registration=:registration,description=:description WHERE id=:id")
    void updateVehicle(@Bind("customer") long customer, @Bind("registration") String registration,
            @Bind("description") String description, @Bind("id") Long id);

    @SqlQuery("SELECT count(*) FROM tyre_set WHERE vehicle_id=:id AND state='STORED'")
    long countStoredVehicleSets(@Bind("id") long id);

    @SqlQuery("SELECT count(*) FROM appointment WHERE vehicle_id=:id AND status IN ('BOOKED','ARRIVED')")
    long countActiveVehicleAppointments(@Bind("id") long id);

    @SqlQuery("""
            SELECT * FROM customer WHERE name ILIKE :pattern OR phone ILIKE :pattern OR email ILIKE :pattern
            ORDER BY name LIMIT 30 OFFSET :offset
            """)
    List<Map<String, Object>> searchCustomers(@Bind("pattern") String pattern, @Bind("offset") int offset);

    @SqlQuery("SELECT * FROM customer WHERE id=:id")
    Optional<Map<String, Object>> customer(@Bind("id") long id);

    @SqlQuery("SELECT * FROM vehicle WHERE customer_id=:id ORDER BY id")
    List<Map<String, Object>> vehicles(@Bind("id") long id);

    @SqlQuery("""
            SELECT w.*,b.due FROM work_order w JOIN balance b ON b.order_id=w.id
            WHERE w.customer_id=:id ORDER BY w.id DESC LIMIT 100
            """)
    List<Map<String, Object>> orderHistory(@Bind("id") long id);

    @SqlQuery("""
            SELECT s.*,ls.locations location_name FROM tyre_set s
            LEFT JOIN set_location_summary ls ON ls.set_id=s.id WHERE s.customer_id=:id
            """)
    List<Map<String, Object>> sets(@Bind("id") long id);

    @SqlQuery("SELECT * FROM customer WHERE id=:customer AND active")
    Optional<Map<String, Object>> activeCustomer(@Bind("customer") long customer);

    @SqlQuery("SELECT id FROM vehicle WHERE id=:vehicle AND customer_id=:customer")
    Optional<Map<String, Object>> requireCustomerVehicle(@Bind("vehicle") Long vehicle, @Bind("customer") long customer);
}
