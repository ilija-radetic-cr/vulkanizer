package rs.radionica.scheduling.web;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;

public record BookingForm(
        Long id, Integer version, Long customer, Long vehicle, Long set,
        Long period, Long lastContact, String slot,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
        Long bay, Long mechanic, Boolean bayRequired,
        @NotNull(message = "Unesite trajanje.") @Min(1) @Max(480) Integer minutes,
        @NotBlank(message = "Unesite dogovorene usluge.")
        @Size(max = 250, message = "Opis može imati najviše 250 znakova.") String description,
        String channel, String note) {
    public BookingForm {
        slot = trim(slot); description = trim(description); channel = trim(channel); note = trim(note);
        bayRequired = Boolean.TRUE.equals(bayRequired);
    }

    @AssertTrue(message = "Izaberite kupca ili sezonu poziva.")
    public boolean isCustomerValid() { return period != null || customer != null; }

    @AssertTrue(message = "Izaberite vreme, majstora i potrebno radno mesto.")
    public boolean isResourcesValid() {
        return !slot.isEmpty() || (start != null && mechanic != null && (!bayRequired || bay != null));
    }

    @AssertTrue(message = "Osvežite podatke o pozivu.")
    public boolean isContactValid() { return period == null || lastContact != null; }

    private static String trim(String value) { return value == null ? "" : value.trim(); }
}
