package rs.radionica.customers.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CustomerForm(
        Long id,
        @NotBlank(message = "Unesite ime kupca.")
        @Size(max = 150, message = "Ime može imati najviše 150 znakova.")
        String name,
        @Size(max = 80, message = "Telefon može imati najviše 80 znakova.")
        String phone,
        @Size(max = 150, message = "E-mail može imati najviše 150 znakova.")
        String email,
        @Size(max = 4000, message = "Napomena može imati najviše 4000 znakova.")
        String note) {

    public CustomerForm {
        name = normalize(name);
        phone = normalize(phone);
        email = normalize(email);
        note = normalize(note);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
