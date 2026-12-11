package rs.radionica.shared.repository;

import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface AuditRepository {
    @SqlUpdate("INSERT INTO audit(entity,entity_id,action,detail,actor) VALUES(:entity,:id,:action,:detail,:actorName)")
    void append(@Bind("entity") String entity, @Bind("id") long id, @Bind("action") String action,
            @Bind("detail") String detail, @Bind("actorName") String actorName);
}
