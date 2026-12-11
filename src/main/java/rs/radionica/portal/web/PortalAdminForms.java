package rs.radionica.portal.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;

public final class PortalAdminForms {
    private PortalAdminForms() {}

    public record Account(@NotNull(message = "Izaberite kupca.") Long customer,
            @NotBlank(message = "Unesite korisničko ime.")
            @Size(max = 74, message = "Korisničko ime može imati najviše 74 znaka.") String username,
            @NotNull(message = "Unesite lozinku.")
            @Size(min = 12, message = "Lozinka mora imati najmanje 12 znakova.") String password) {
        public Account { username = username == null ? "" : username.trim(); }
    }

    public record Accept(@NotNull Long id,
            @NotNull(message = "Unesite datum i vreme.")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @NotNull @Min(1) @Max(480) Integer minutes,
            Long bay,
            @NotNull(message = "Izaberite majstora.") Long mechanic) {}

    public record Decline(@NotNull Long id, @NotBlank(message = "Unesite razlog odbijanja.")
            @Size(max = 1000, message = "Razlog može imati najviše 1000 znakova.") String note) {
        public Decline { note = note == null ? "" : note.trim(); }
    }
}
