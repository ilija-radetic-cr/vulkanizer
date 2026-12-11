package rs.radionica.web;

import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component("ui")
public class Ui {
    private static final Map<String, String> LABELS = Map.ofEntries(Map.entry("WAITING", "Čeka"),
            Map.entry("WORKING", "U radu"), Map.entry("PAUSED", "Na čekanju"), Map.entry("READY", "Spremno"),
            Map.entry("HANDED", "Predato"), Map.entry("CANCELLED", "Otkazano"),
            Map.entry("BOOKED", "Zakazano"), Map.entry("ARRIVED", "Stigao"),
            Map.entry("COMPLETED", "Poseta završena"), Map.entry("NO_SHOW", "Nije došao"),
            Map.entry("STORED", "Na čuvanju"), Map.entry("OUT", "Izdat / van skladišta"),
            Map.entry("APPROVED", "Odobreno"), Map.entry("PENDING", "Čeka odluku"),
            Map.entry("REJECTED", "Odbijeno"), Map.entry("PAYMENT", "Uplata"), Map.entry("VOID", "Storno"),
            Map.entry("REFUND", "Povraćaj"), Map.entry("CASH", "Gotovina"), Map.entry("CARD", "Kartica"),
            Map.entry("TRANSFER", "Prenos na račun"), Map.entry("RECEIPT", "Prijem robe"),
            Map.entry("ADJUST", "Popisna razlika"), Map.entry("ISSUE", "Izdavanje"), Map.entry("RETURN", "Povrat robe"),
            Map.entry("RECEIVE", "Prijem na čuvanje"), Map.entry("MOVE", "Premeštanje"), Map.entry("RENEW", "Produženje čuvanja"));

    public String label(Object value) {
        return LABELS.getOrDefault(String.valueOf(value), String.valueOf(value));
    }

    public String date(Object value) {
        if (value == null)
            return "—";
        if (value instanceof java.sql.Timestamp t)
            return t.toInstant()
                    .atZone(rs.radionica.scheduling.ScheduleService.ZONE)
                    .format(DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm"));
        return value.toString();
    }

    public String time(Object value) {
        return value instanceof java.sql.Timestamp t
                ? t.toInstant()
                          .atZone(rs.radionica.scheduling.ScheduleService.ZONE)
                          .format(DateTimeFormatter.ofPattern("HH:mm"))
                : date(value);
    }

    public String local(Object value) {
        if (value instanceof java.sql.Timestamp t)
            return t.toInstant()
                    .atZone(rs.radionica.scheduling.ScheduleService.ZONE)
                    .toLocalDateTime()
                    .toString();
        return "";
    }

    public String uuid() {
        return UUID.randomUUID().toString();
    }
}
