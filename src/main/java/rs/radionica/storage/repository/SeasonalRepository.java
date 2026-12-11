package rs.radionica.storage.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jdbi.v3.sqlobject.customizer.Bind;
import org.jdbi.v3.sqlobject.statement.SqlQuery;
import org.jdbi.v3.sqlobject.statement.SqlUpdate;

public interface SeasonalRepository {
    @SqlQuery("SELECT s.id FROM storage_period p JOIN tyre_set s ON s.id=p.set_id WHERE p.id=:period FOR UPDATE OF s")
    Optional<Long> lockSetForPeriod(@Bind("period") long period);

    @SqlQuery("SELECT * FROM call_candidate WHERE period_id=:period")
    Optional<Map<String, Object>> callCandidate(@Bind("period") long period);

    @SqlQuery("""
            SELECT c.period_id,c.renewal_order_id AS order_id,p.set_id,m.request_input
            FROM seasonal_contact c
            JOIN storage_period p ON p.id=c.period_id
            JOIN work_order w ON w.id=c.renewal_order_id
            JOIN movement m ON m.order_id=w.id AND m.set_id=p.set_id AND m.request_key=w.request_key
            WHERE w.request_key=:key AND m.kind='RENEW'
            """)
    List<Map<String, Object>> renewalForRequest(@Bind("key") UUID key);

    @SqlUpdate("INSERT INTO seasonal_contact_opt_out(period_id,actor,reason) VALUES(:period,:actorName,:reason)")
    void recordOptOut(@Bind("period") long period, @Bind("actorName") String actorName, @Bind("reason") String reason);

    @SqlUpdate("DELETE FROM seasonal_contact_opt_out WHERE period_id=:period")
    int removeOptOut(@Bind("period") long period);

    @SqlUpdate("INSERT INTO seasonal_contact(period_id,actor,next_call,note) VALUES(:period,:actorName,:next,:note)")
    void recordCallback(@Bind("period") long period, @Bind("actorName") String actorName,
            @Bind("next") LocalDate next, @Bind("note") String note);

    @SqlUpdate("INSERT INTO seasonal_contact(period_id,actor,renewal_order_id,note) VALUES(:period,:actorName,:order,:note)")
    void recordRenewal(@Bind("period") long period, @Bind("actorName") String actorName,
            @Bind("order") long order, @Bind("note") String note);

    @SqlUpdate("INSERT INTO seasonal_contact(period_id,actor,appointment_id,note) VALUES(:period,:actorName,:appointment,:note)")
    void recordBooking(@Bind("period") long period, @Bind("actorName") String actorName,
            @Bind("appointment") long appointment, @Bind("note") String note);

    @SqlQuery("""
            SELECT * FROM call_candidate WHERE next_call IS NULL OR next_call<=(now() AT TIME ZONE 'Europe/Belgrade')::date
            ORDER BY coalesce(next_call,due_date),name,label
            """)
    List<Map<String, Object>> callsDue();
}
