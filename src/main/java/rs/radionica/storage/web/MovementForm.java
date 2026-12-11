package rs.radionica.storage.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import java.time.LocalDate;
import jakarta.validation.constraints.AssertTrue;
import org.springframework.format.annotation.DateTimeFormat;

public record MovementForm(
        @NotBlank(message = "Izaberite skladišnu radnju.") String action,
        @NotNull(message = "Izaberite komplet.") Long set,
        @NotBlank(message = "Unesite napomenu o kretanju.")
        @Size(max = 2000, message = "Napomena može imati najviše 2000 znakova.") String note,
        @NotNull(message = "Osvežite nalog i pokušajte ponovo.") UUID requestKey,
        Long incoming, Long location, @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate due,
        String price, String recipient) {
    public MovementForm {
        action = action == null ? "" : action.trim();
        note = note == null ? "" : note.trim();
        price = price == null ? "" : price.trim();
        recipient = recipient == null ? "" : recipient.trim();
    }

    @AssertTrue(message = "Unesite lokaciju za izabranu radnju.")
    public boolean isLocationValid() {
        return !java.util.Set.of("RECEIVE", "MOVE", "EXCHANGE").contains(action) || location != null;
    }

    @AssertTrue(message = "Unesite rok i cenu čuvanja.")
    public boolean isPeriodValid() {
        return !java.util.Set.of("RECEIVE", "RENEW", "EXCHANGE").contains(action)
                || (due != null && !price.isBlank());
    }

    @AssertTrue(message = "Izaberite ulazni komplet i unesite primaoca.")
    public boolean isExchangeValid() {
        return !"EXCHANGE".equals(action) || (incoming != null && !recipient.isBlank());
    }
}
