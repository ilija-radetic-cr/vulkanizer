package rs.radionica.orders.web;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record OrderForm(
        @NotNull(message = "Osvežite stranicu i pokušajte ponovo.") UUID requestKey,
        Long customer, Long vehicle,
        @Size(max = 250, message = "Opis može imati najviše 250 znakova.") String subject,
        @Size(max = 400, message = "Kontakt može imati najviše 400 znakova.") String contact,
        Long appointment, Long related, Integer version, String visitKind) {
    public OrderForm {
        subject = subject == null ? "" : subject.trim();
        contact = contact == null ? "" : contact.trim();
        visitKind = visitKind == null ? "" : visitKind.trim();
    }

    @AssertTrue(message = "Unesite vozilo ili predmet rada.")
    public boolean isSubjectValid() {
        return appointment != null || !subject.isBlank();
    }
}
