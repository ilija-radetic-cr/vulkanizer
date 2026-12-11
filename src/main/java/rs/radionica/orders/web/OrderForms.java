package rs.radionica.orders.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class OrderForms {
    private OrderForms() {}

    public record Version(@NotNull(message = "Osvežite nalog i pokušajte ponovo.") Integer version) {}

    public record Add(@NotNull Integer version, @NotNull(message = "Izaberite uslugu.") Long service,
            @NotBlank(message = "Unesite količinu.") String quantity, Boolean extra) {
        public Add { quantity = trim(quantity); extra = Boolean.TRUE.equals(extra); }
    }

    public record PackageItem(@NotNull Integer version,
            @org.springframework.web.bind.annotation.BindParam("package")
            @NotNull(message = "Izaberite paket.") Long packageId) {}

    public record Assignment(@NotNull Integer version,
            @NotNull(message = "Izaberite majstora.") Long mechanic) {}

    public record Item(@NotNull Integer version, @NotNull(message = "Izaberite stavku.") Long item,
            @NotBlank(message = "Izaberite radnju.") String action, String reason) {
        public Item { action = trim(action); reason = trim(reason); }
    }

    public record State(@NotNull Integer version, @NotBlank(message = "Izaberite stanje.") String next,
            Long bay, Long mechanic, Boolean keepBay, String reason) {
        public State { next = trim(next); reason = trim(reason); keepBay = Boolean.TRUE.equals(keepBay); }
    }

    public record Note(@NotNull Integer version, @NotBlank(message = "Unesite napomenu.")
            @Size(max = 4000, message = "Napomena može imati najviše 4000 znakova.") String note,
            @NotNull(message = "Unesite prioritet.") Integer priority) {
        public Note { note = trim(note); }
    }

    public record Draft(@NotBlank(message = "Unesite belešku.")
            @Size(max = 4000, message = "Beleška može imati najviše 4000 znakova.") String body) {
        public Draft { body = trim(body); }
    }

    private static String trim(String value) { return value == null ? "" : value.trim(); }
}
