package rs.radionica.printing;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;

public interface PrintRepository {
    @SqlQuery("SELECT id,subject,contact,status,arrived_at,note FROM work_order WHERE id=:id")
    Optional<Map<String, Object>> printableOrder(@Bind("id") long id);

    @SqlQuery("SELECT description,quantity,unit,approval,done FROM order_item WHERE order_id=:id ORDER BY id")
    List<Map<String, Object>> printableItems(@Bind("id") long id);

    @SqlQuery("SELECT * FROM bill WHERE id=:id")
    Optional<Map<String, Object>> printableBill(@Bind("id") long id);

    @SqlQuery("""
            SELECT id,set_id,order_id,kind,from_location,to_location,note,actor,created_at,snapshot,locations
            FROM movement WHERE id=:id
            """)
    Optional<Map<String, Object>> printableMovement(@Bind("id") long id);
}
