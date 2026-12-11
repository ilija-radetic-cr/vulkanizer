package rs.radionica.scheduling.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CancelAppointmentForm(
        @NotNull(message = "Osvežite termin i pokušajte ponovo.") Integer version,
        @NotBlank(message = "Izaberite status.") String status,
        @NotBlank(message = "Unesite razlog.")
        @Size(max = 1000, message = "Razlog može imati najviše 1000 znakova.") String reason) {
    public CancelAppointmentForm {
        status = status == null ? "" : status.trim();
        reason = reason == null ? "" : reason.trim();
    }
}
