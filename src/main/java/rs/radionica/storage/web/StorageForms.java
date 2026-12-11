package rs.radionica.storage.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;

public final class StorageForms {
    private StorageForms() {}

    public record SetForm(
            @NotNull(message = "Izaberite kupca.") Long customer, Long vehicle,
            @NotBlank(message = "Unesite oznaku.")
            @Size(max = 80, message = "Oznaka može imati najviše 80 znakova.") String label,
            @NotNull(message = "Unesite broj guma.") @Min(1) @Max(12) Integer quantity,
            @NotBlank(message = "Izaberite sezonu.") String season, Boolean rims,
            @NotBlank(message = "Unesite opis kompleta.")
            @Size(max = 4000, message = "Opis može imati najviše 4000 znakova.") String details) {
        public SetForm {
            label = trim(label); season = trim(season); details = trim(details); rims = Boolean.TRUE.equals(rims);
        }
    }

    public record Renewal(@NotNull(message = "Osvežite podatke o pozivu.") Long lastContact,
            @NotNull(message = "Unesite novi rok.")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate due,
            @NotBlank(message = "Unesite cenu.") String price,
            @NotBlank(message = "Unesite dogovor.")
            @Size(max = 1000, message = "Dogovor može imati najviše 1000 znakova.") String note,
            @NotNull(message = "Osvežite stranicu i pokušajte ponovo.") UUID requestKey) {
        public Renewal { price = trim(price); note = trim(note); }
    }

    public record Detail(@NotNull(message = "Izaberite poziciju.") @Min(1) Integer position,
            String brand, String dimension, @Size(max = 20, message = "DOT može imati najviše 20 znakova.") String dot,
            String tread, String damage) {
        public Detail {
            brand = trim(brand); dimension = trim(dimension); dot = trim(dot);
            tread = trim(tread); damage = trim(damage);
        }
    }

    public record StopCalling(@NotNull Long lastContact,
            @NotBlank(message = "Unesite razlog.") @Size(max = 500) String reason) {
        public StopCalling { reason = trim(reason); }
    }

    public record Callback(@NotNull Long lastContact,
            @NotNull(message = "Izaberite datum poziva.")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate next,
            @NotBlank(message = "Unesite ishod razgovora.") @Size(max = 500) String note) {
        public Callback { note = trim(note); }
    }

    private static String trim(String value) { return value == null ? "" : value.trim(); }
}
