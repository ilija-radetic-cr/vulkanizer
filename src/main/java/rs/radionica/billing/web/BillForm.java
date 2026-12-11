package rs.radionica.billing.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record BillForm(
        @NotNull(message = "Osvežite nalog i pokušajte ponovo.") Integer version,
        @NotBlank(message = "Unesite iznos popusta.")
        @jakarta.validation.constraints.DecimalMin(value = "0", message = "Unesite ispravan iznos popusta.") String discount,
        String reason, String correctedTotal) {
    public BillForm {
        discount = discount == null ? "" : discount.trim();
        reason = reason == null ? "" : reason.trim();
        correctedTotal = correctedTotal == null ? "" : correctedTotal.trim();
    }
}
