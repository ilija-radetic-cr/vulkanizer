package rs.radionica.orders.repository;

import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface DraftRepository {
    @SqlUpdate("INSERT INTO draft(user_id,username,kind,body) VALUES(:accountId,:username,'ORDER',:body)")
    void saveDraft(@Bind("accountId") long accountId, @Bind("username") String username, @Bind("body") String body);

    @SqlUpdate("DELETE FROM draft WHERE id=:id AND user_id=:accountId")
    void deleteDraft(@Bind("id") long id, @Bind("accountId") long accountId);
}
