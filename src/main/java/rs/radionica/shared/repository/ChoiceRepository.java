package rs.radionica.shared.repository;

import java.util.List;
import java.util.Map;
import org.jdbi.v3.sqlobject.statement.SqlQuery;

public interface ChoiceRepository {
    @SqlQuery("SELECT * FROM customer WHERE active ORDER BY name")
    List<Map<String, Object>> activeCustomers();

    @SqlQuery("""
                SELECT v.*,c.name customer_name
                FROM vehicle v
                LEFT
                JOIN customer c ON c.id=v.customer_id
                WHERE v.active
                ORDER BY registration
                """)
    List<Map<String, Object>> activeVehicles();

    @SqlQuery("SELECT * FROM service WHERE active ORDER BY name")
    List<Map<String, Object>> activeServices();

    @SqlQuery("SELECT * FROM bay WHERE active ORDER BY id")
    List<Map<String, Object>> activeBays();

    @SqlQuery("""
                SELECT id,display_name
                FROM app_user
                WHERE active
                AND role IN ('OWNER','MECHANIC')
                ORDER BY display_name
                """)
    List<Map<String, Object>> activeMechanics();

    @SqlQuery("""
                SELECT l.*,coalesce(sum(sl.quantity),0) occupied, string_agg(s.label || ' (' || sl.quantity || ' kom)', ', '
                ORDER BY s.label) labels
                FROM location l
                LEFT
                JOIN set_location sl ON sl.location_id=l.id
                LEFT
                JOIN tyre_set s ON s.id=sl.set_id
                WHERE l.active
                GROUP BY l.id
                ORDER BY l.name
                """)
    List<Map<String, Object>> activeLocations();

    @SqlQuery("""
                SELECT l.id,l.name,l.capacity,coalesce(sum(sl.quantity),0) occupied
                FROM location l LEFT JOIN set_location sl ON sl.location_id=l.id
                WHERE l.active GROUP BY l.id ORDER BY l.name
                """)
    List<Map<String, Object>> locationsForWork();

    @SqlQuery("SELECT * FROM tyre_set WHERE active ORDER BY label")
    List<Map<String, Object>> activeSets();

}
