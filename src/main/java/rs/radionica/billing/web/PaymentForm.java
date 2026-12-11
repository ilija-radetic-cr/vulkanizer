package rs.radionica.billing.web;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record PaymentForm(
        @NotNull(message = "Osvežite nalog da biste videli trenutno stanje.") Integer version,
        @NotNull(message = "Osvežite nalog i pokušajte ponovo.") UUID requestKey,
        @NotBlank(message = "Unesite iznos uplate.")
        @DecimalMin(value = "0", inclusive = false, message = "Unesite ispravan pozitivan iznos.") String amount,
        @NotBlank(message = "Izaberite način uplate.") String method) {
    public PaymentForm {
        amount = amount == null ? "" : amount.trim();
        method = method == null ? "" : method.trim();
    }
}
