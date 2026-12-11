package rs.radionica.portal.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;

public record BookingRequestForm(
        @NotNull(message = "Izaberite uslugu.") Long service,
        @NotNull @Min(1) @Max(480) Integer quantity,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        Long vehicle, Long set,
        @NotNull(message = "Izaberite slobodan termin.")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
        @NotNull(message = "Prikažite aktuelne slobodne termine.") @Min(1) @Max(480) Integer minutes,
        @Size(max = 500, message = "Napomena može imati najviše 500 znakova.") String note,
        @NotNull(message = "Osvežite ponudu termina.") UUID requestKey) {
    public BookingRequestForm {
        note = note == null ? "" : note.trim();
    }
}
