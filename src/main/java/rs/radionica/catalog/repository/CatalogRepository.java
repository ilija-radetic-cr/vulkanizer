package rs.radionica.catalog.repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;

public interface CatalogRepository {
    @SqlQuery("SELECT * FROM service WHERE active AND NOT storage_tariff ORDER BY name")
    List<Map<String, Object>> serviceOptions();

    @SqlQuery("SELECT price FROM service WHERE active AND storage_tariff")
    List<Map<String, Object>> storageTariff();

    @SqlQuery("SELECT * FROM service WHERE id=:service AND active AND NOT storage_tariff")
    Optional<Map<String, Object>> service(@Bind("service") Long service);

    @SqlQuery("SELECT * FROM service ORDER BY id")
    List<Map<String, Object>> catalog();

    @SqlQuery("""
            SELECT p.name,s.name service_name,i.quantity
            FROM package_item i JOIN package p ON p.id=i.package_id
            JOIN service s ON s.id=i.service_id ORDER BY p.id
            """)
    List<Map<String, Object>> packageContents();

    @SqlQuery("SELECT * FROM package")
    List<Map<String, Object>> packageOptions();
}
