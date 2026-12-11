package rs.radionica.customers.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VehicleForm(
        Long id,
        @NotNull(message = "Izaberite kupca.") Long customer,
        @NotBlank(message = "Unesite registraciju.")
        @Size(max = 40, message = "Registracija može imati najviše 40 znakova.") String registration,
        @NotBlank(message = "Unesite marku i model.")
        @Size(max = 200, message = "Opis može imati najviše 200 znakova.") String description) {
    public VehicleForm {
        registration = registration == null ? "" : registration.trim();
        description = description == null ? "" : description.trim();
    }
}
