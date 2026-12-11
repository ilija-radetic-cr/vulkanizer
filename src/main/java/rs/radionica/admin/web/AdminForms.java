package rs.radionica.admin.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;
import org.springframework.format.annotation.DateTimeFormat;

public final class AdminForms {
    private AdminForms() {}

    public record Service(Long id,
            @NotBlank(message = "Unesite naziv usluge.")
            @Size(max = 150, message = "Naziv može imati najviše 150 znakova.") String name,
            @NotBlank(message = "Unesite jedinicu mere.")
            @Size(max = 30, message = "Jedinica može imati najviše 30 znakova.") String unit,
            @NotBlank(message = "Unesite cenu.") String price,
            @NotNull(message = "Unesite trajanje.") @Min(1) @Max(480) Integer minutes,
            Boolean perUnit, Boolean bayRequired, Boolean active) {
        public Service {
            name = trim(name); unit = trim(unit); price = trim(price);
            perUnit = Boolean.TRUE.equals(perUnit); bayRequired = Boolean.TRUE.equals(bayRequired); active = Boolean.TRUE.equals(active);
        }
    }

    public record User(Long id,
            @NotBlank(message = "Unesite korisničko ime.")
            @Size(max = 80, message = "Korisničko ime može imati najviše 80 znakova.") String username,
            @NotBlank(message = "Unesite ime.")
            @Size(max = 120, message = "Ime može imati najviše 120 znakova.") String name,
            String password, @NotBlank(message = "Izaberite ulogu.") String role, Boolean active) {
        public User {
            username = trim(username); name = trim(name); role = trim(role);
            password = password == null ? "" : password; active = Boolean.TRUE.equals(active);
        }
    }

    public record Resource(@NotBlank(message = "Izaberite vrstu resursa.") String type,
            @NotBlank(message = "Unesite naziv.")
            @Size(max = 80, message = "Naziv može imati najviše 80 znakova.") String name,
            @NotNull(message = "Unesite kapacitet.") Integer capacity) {
        public Resource { type = trim(type); name = trim(name); }
    }

    public record PackageItem(String name, @org.springframework.web.bind.annotation.BindParam("package") Long packageId,
            @NotNull(message = "Izaberite uslugu.") Long service,
            @NotBlank(message = "Unesite količinu.") String quantity) {
        public PackageItem { name = trim(name); quantity = trim(quantity); }
    }

    public record Hours(@NotNull @Min(1) @Max(7) Integer weekday,
            @NotNull(message = "Unesite početak radnog vremena.")
            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime opens,
            @NotNull(message = "Unesite kraj radnog vremena.")
            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime closes, Boolean active) {
        public Hours { active = Boolean.TRUE.equals(active); }
    }

    public record Location(@NotNull(message = "Izaberite lokaciju.") Long id,
            @NotBlank(message = "Unesite naziv.")
            @Size(max = 80, message = "Naziv može imati najviše 80 znakova.") String name,
            @NotNull(message = "Unesite kapacitet.") @Min(value = 1, message = "Kapacitet mora biti pozitivan.")
            Integer capacity, Boolean active) {
        public Location { name = trim(name); active = Boolean.TRUE.equals(active); }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
