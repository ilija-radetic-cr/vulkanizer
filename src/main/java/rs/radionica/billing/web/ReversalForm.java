package rs.radionica.billing.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record ReversalForm(
        @NotNull(message = "Osvežite nalog da biste videli trenutno stanje.") Integer version,
        @NotNull(message = "Izaberite uplatu.") Long payment,
        @NotNull(message = "Osvežite nalog i pokušajte ponovo.") UUID requestKey,
        @NotBlank(message = "Unesite iznos korekcije.")
        @jakarta.validation.constraints.DecimalMin(value = "0", inclusive = false,
                message = "Unesite ispravan pozitivan iznos.") String amount,
        @NotBlank(message = "Izaberite vrstu korekcije.") String kind,
        @NotBlank(message = "Unesite razlog korekcije.")
        @Size(max = 1000, message = "Razlog može imati najviše 1000 znakova.") String reason) {
    public ReversalForm {
        amount = amount == null ? "" : amount.trim();
        kind = kind == null ? "" : kind.trim();
        reason = reason == null ? "" : reason.trim();
    }
}
