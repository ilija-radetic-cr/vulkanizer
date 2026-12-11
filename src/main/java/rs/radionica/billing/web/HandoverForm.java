package rs.radionica.billing.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record HandoverForm(
        @NotNull(message = "Osvežite nalog i pokušajte ponovo.") Integer version,
        @NotBlank(message = "Unesite ime primaoca.")
        @Size(max = 200, message = "Ime može imati najviše 200 znakova.") String recipient,
        String reason) {
    public HandoverForm {
        recipient = recipient == null ? "" : recipient.trim();
        reason = reason == null ? "" : reason.trim();
    }
}
