package rs.radionica.shared;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;

public final class Values {
    private Values() {}

    public static long id(Map<String, Object> r, String key) {
        return ((Number) r.get(key)).longValue();
    }

    public static String str(Map<String, Object> r, String key) {
        return Objects.toString(r.get(key), "");
    }

    public static BigDecimal decimal(Map<String, Object> r, String key) {
        return new BigDecimal(str(r, key));
    }
}
