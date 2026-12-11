package rs.radionica.config.repository;

import java.util.List;
import java.util.Map;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface BootstrapRepository {
    @SqlQuery("SELECT count(*) FROM app_user")
    long accountCount();

    @SqlQuery("SELECT pg_advisory_xact_lock(84126)")
    List<Map<String, Object>> lockBootstrap();

    @SqlUpdate("""
            INSERT INTO app_user(username,display_name,password_hash,role)
            VALUES('admin','Vlasnik',:passwordHash,'OWNER')
            """)
    void createOwner(@Bind("passwordHash") String passwordHash);

    @SqlQuery("SELECT count(*) FROM customer")
    long customerCount();

    @SqlUpdate("""
            INSERT INTO customer(name,phone,note)
            VALUES('Marko Petrović','0600000001','Primer podataka'),('Jelena Jović','0600000002','Primer podataka')
            """)
    void insertDemoCustomers();

    @SqlUpdate("""
            INSERT INTO vehicle(customer_id,registration,description) SELECT id,'BG 123 AB','Volkswagen Golf'
            FROM customer WHERE name='Marko Petrović'
            """)
    void insertGolf();

    @SqlUpdate("""
            INSERT INTO vehicle(customer_id,registration,description) SELECT id,'NS 456 CD','Škoda Fabia'
            FROM customer WHERE name='Jelena Jović'
            """)
    void insertFabia();
}
