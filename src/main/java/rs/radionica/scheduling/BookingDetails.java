package rs.radionica.scheduling;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Map;
import rs.radionica.shared.Rules;

public record BookingDetails(long customer, Long vehicle, String description, String channel,
        OffsetDateTime from, OffsetDateTime to, Long bay, long mechanic, Long setId, String note) {
    public static int duration(Map<String, Object> service, BigDecimal quantity) {
        var minutes = BigDecimal.valueOf(((Number) service.get("minutes")).longValue());
        if (Boolean.TRUE.equals(service.get("per_unit")))
            minutes = minutes.multiply(quantity).setScale(0, RoundingMode.CEILING);
        Rules.require(minutes.signum() > 0 && minutes.compareTo(BigDecimal.valueOf(480)) <= 0,
                "Ukupno trajanje mora biti između 1 i 480 minuta.");
        return minutes.intValueExact();
    }
}
