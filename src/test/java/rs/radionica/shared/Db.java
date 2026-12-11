package rs.radionica.shared;

import java.util.List;
import java.util.Map;
import org.jdbi.v3.core.Jdbi;
import org.springframework.stereotype.Repository;
import rs.radionica.error.BusinessException;
import rs.radionica.error.RecordNotFoundException;

/** Executes parameterized repository statements on the Spring-managed connection. */
@Repository
public class Db {
    private final Jdbi jdbi;

    public Db(Jdbi jdbi) {
        this.jdbi = jdbi;
    }

    public List<Map<String, Object>> rows(String sql, Object... args) {
        return jdbi.withHandle(h -> {
            var q = h.createQuery(sql);
            for (int i = 0; i < args.length; i++) q.bind(i, args[i]);
            return q.mapToMap().list();
        });
    }

    public Map<String, Object> one(String sql, Object... args) {
        var r = rows(sql, args);
        return r.stream().findFirst().orElse(null);
    }

    public long number(String sql, Object... args) {
        return jdbi.withHandle(h -> {
            var q = h.createQuery(sql);
            for (int i = 0; i < args.length; i++) q.bind(i, args[i]);
            return q.mapTo(Long.class).one();
        });
    }

    public Map<String, Object> requiredRecord(String sql, Object... args) {
        Map<String, Object> result = one(sql, args);
        if (result == null)
            throw new RecordNotFoundException("Zapis nije pronađen.");
        return result;
    }

    public Map<String, Object> requiredWithMessage(String sql, String message, Object... args) {
        Map<String, Object> result = one(sql, args);
        if (result == null)
            throw new BusinessException(message);
        return result;
    }


    public int execute(String sql, Object... args) {
        return jdbi.withHandle(h -> {
            var q = h.createUpdate(sql);
            for (int i = 0; i < args.length; i++) q.bind(i, args[i]);
            return q.execute();
        });
    }

    public long insert(String sql, Object... args) {
        return number(sql + " RETURNING id", args);
    }
}
