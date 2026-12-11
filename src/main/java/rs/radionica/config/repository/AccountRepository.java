package rs.radionica.config.repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;

public interface AccountRepository {
    @SqlQuery("""
            SELECT id, access_version, username, password_hash, role
            FROM app_user WHERE username = :username AND active
            """)
    List<Map<String, Object>> findActiveAccount(@Bind("username") String username);

    @SqlQuery("SELECT count(*) FROM app_user WHERE username=:username")
    long countByUsername(@Bind("username") String username);

    @SqlQuery("""
            SELECT count(*) FROM app_user
            WHERE id = :accountId AND active AND access_version = :accessVersion
            """)
    long countCurrentSessions(@Bind("accountId") long accountId, @Bind("accessVersion") long accessVersion);

    @SqlQuery("SELECT id FROM app_user WHERE id=:mechanic AND active AND role IN ('OWNER','MECHANIC')")
    Optional<Long> findMechanic(@Bind("mechanic") long mechanic);
}
