package rs.radionica.shared;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.math.BigDecimal;
import java.util.Objects;

/** Stable representation of the submitted fields, independent of later changes to the order or stock. */
public final class RequestData {
    private RequestData() {}

    public static String encode(Object... fields) {
        var array = JsonNodeFactory.instance.arrayNode();
        for (Object field : fields) {
            String value = field instanceof BigDecimal number ? number.stripTrailingZeros().toPlainString()
                                                              : Objects.toString(field, null);
            array.add(value);
        }
        return array.toString();
    }

    public static void requireMatch(String submitted, Object saved) {
        Rules.require(saved != null, "Zahtev je ranije obrađen. Proverite sačuvani zapis pre nove radnje.");
        Rules.require(
                submitted.equals(saved), "Ovaj zahtev je već obrađen sa drugim podacima. Osvežite prikaz.");
    }
}
