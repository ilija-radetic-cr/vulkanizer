package rs.radionica.scheduling.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;

public record ResourceBlockForm(
        Long bay, Long mechanic,
        @NotNull(message = "Unesite početak.")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
        @NotNull(message = "Unesite kraj.")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
        @NotBlank(message = "Unesite razlog.")
        @Size(max = 1000, message = "Razlog može imati najviše 1000 znakova.") String reason) {
    public ResourceBlockForm {
        reason = reason == null ? "" : reason.trim();
    }
}
